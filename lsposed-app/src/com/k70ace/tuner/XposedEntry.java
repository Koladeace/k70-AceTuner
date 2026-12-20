package com.k70ace.tuner;

import android.app.AndroidAppHelper;
import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;

import org.json.JSONObject;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class XposedEntry implements IXposedHookLoadPackage {
    private static final String TAG = "K70Tuner";

    private static final String[] DEFAULT_SKIP_WORDS = splitWords(ConfigStore.DEFAULT_PROTECTED_WORDS);
    private static final AtomicInteger CLAMP_LOGS = new AtomicInteger(0);
    private static final AtomicBoolean AUX_LOGGED = new AtomicBoolean(false);
    private static final long CONFIG_CACHE_MS = 60000L;
    private static volatile String currentPackage = "";
    private static volatile String currentProcess = "";
    private static volatile boolean observerRegistered = false;
    private static ContentObserver contentObserver;

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (lpparam == null || lpparam.packageName == null) return;
        final String pkg = lpparam.packageName;
        if (isProtectedPackage(pkg)) return;
        currentPackage = pkg;
        currentProcess = lpparam.processName == null ? pkg : lpparam.processName;

        try {
            final Class<?> wakeLock = XposedHelpers.findClass("android.os.PowerManager$WakeLock", lpparam.classLoader);
            if (wakeLock == null) return;

            int hooked = 0;
            hooked += hookIfExists(wakeLock, "acquire", new Class<?>[0], new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    handleAcquireNoArg(param);
                }
            });
            hooked += hookIfExists(wakeLock, "acquire", new Class<?>[] { long.class }, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    handleAcquireTimeout(param);
                }
            });
            hooked += hookIfExists(wakeLock, "acquireUninterruptibly", new Class<?>[0], new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    handleAcquireUninterruptiblyNoArg(param);
                }
            });
            hooked += hookIfExists(wakeLock, "acquireUninterruptibly", new Class<?>[] { long.class }, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    handleAcquireTimeout(param);
                }
            });

            if (hooked == 0) {
                XposedBridge.log(TAG + ": no se encontro ningun metodo acquire en " + pkg);
                return;
            }

            String procLabel = currentProcess.equals(pkg) ? pkg : pkg + " (" + currentProcess + ")";
            XposedBridge.log(TAG + ": hooks instalados en " + pkg + " (" + hooked + " metodos)" + (procLabel.equals(pkg) ? "" : " [" + currentProcess + "]"));

            // Leer configuracion y registrar ContentObserver para aplicar cambios al instante.
            try {
                XposedHelpers.findAndHookMethod("android.app.Application", lpparam.classLoader, "attach", Context.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Context app = (Context) param.args[0];
                            Config cfg = Config.get(app);
                            registerObserver(app);
                            if (cfg.skipAuxiliary && isAuxiliaryProcess() && AUX_LOGGED.compareAndSet(false, true)) {
                                XposedBridge.log(TAG + ": auxiliar omitido " + pkg + " (" + currentProcess + ")");
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": error instalando hooks en " + pkg + ": " + t);
        }
    }

    private static int hookIfExists(Class<?> clazz, String methodName, Class<?>[] params, XC_MethodHook callback) {
        try {
            Method m = XposedHelpers.findMethodExactIfExists(clazz, methodName, (Object[]) params);
            if (m == null) return 0;
            XposedBridge.hookMethod(m, callback);
            return 1;
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": no se pudo enganchar " + methodName + " en " + clazz.getName() + ": " + t);
            return 0;
        }
    }

    private static boolean isProtectedPackage(String pkg) {
        if (pkg.equals("android") || pkg.equals("com.k70ace.tuner")) return true;
        if (pkg.startsWith("com.android.")) return true;
        if (pkg.startsWith("com.miui.") || pkg.startsWith("com.xiaomi.")) return true;
        if (pkg.startsWith("com.qualcomm.") || pkg.startsWith("com.mediatek.")) return true;
        if (pkg.equals("com.google.android.gms") || pkg.equals("com.google.android.gsf")) return true;
        if (pkg.startsWith("com.google.android.webview")) return true;
        return false;
    }

    private static boolean isAuxiliaryProcess() {
        String proc = currentProcess;
        return proc != null && proc.contains(":");
    }

    private static void registerObserver(Context appCtx) {
        if (observerRegistered || appCtx == null) return;
        observerRegistered = true;
        try {
            Handler handler = new Handler(Looper.getMainLooper());
            contentObserver = new ContentObserver(handler) {
                @Override
                public void onChange(boolean selfChange) {
                    Config.invalidate();
                }

                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    Config.invalidate();
                }
            };
            ContentResolver cr = appCtx.getContentResolver();
            for (String key : GlobalConfig.ALL_KEYS) {
                cr.registerContentObserver(Settings.Global.getUriFor(key), false, contentObserver);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean shouldSkip(Config cfg, Context ctx) {
        if (!cfg.enabled || !cfg.clamp) return true;
        if (cfg.skipAuxiliary && isAuxiliaryProcess()) return true;
        if (cfg.isAppDisabled(currentPackage)) return true;
        if (cfg.screenOffOnly && ctx != null) {
            try {
                PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                if (pm != null && pm.isInteractive()) return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static void handleAcquireNoArg(XC_MethodHook.MethodHookParam param) {
        try {
            WakeInfo info = inspect(param.thisObject);
            if (info == null) return;
            Context ctx = currentContext();
            Config cfg = Config.get(ctx);
            if (shouldSkip(cfg, ctx) || !cfg.noarg) return;
            if (cfg.skipEssential && isEssentialTag(info.tag, cfg)) return;

            int sec = cfg.maxSecFor(currentPackage);
            param.setResult(null);
            long ms = sec * 1000L;
            XposedHelpers.callMethod(param.thisObject, "acquire", ms);
            logClamp(info.tag, "acquire()->acquire(" + sec + "s)");
        } catch (Throwable t) {
            // Never crash the target app.
        }
    }

    private static void handleAcquireUninterruptiblyNoArg(XC_MethodHook.MethodHookParam param) {
        try {
            WakeInfo info = inspect(param.thisObject);
            if (info == null) return;
            Context ctx = currentContext();
            Config cfg = Config.get(ctx);
            if (shouldSkip(cfg, ctx) || !cfg.noarg) return;
            if (cfg.skipEssential && isEssentialTag(info.tag, cfg)) return;

            int sec = cfg.maxSecFor(currentPackage);
            param.setResult(null);
            long ms = sec * 1000L;
            try {
                XposedHelpers.callMethod(param.thisObject, "acquireUninterruptibly", ms);
            } catch (Throwable missingOverload) {
                XposedHelpers.callMethod(param.thisObject, "acquire", ms);
            }
            logClamp(info.tag, "acquireUninterruptibly()->timeout(" + sec + "s)");
        } catch (Throwable t) {
            // Never crash the target app.
        }
    }

    private static void handleAcquireTimeout(XC_MethodHook.MethodHookParam param) {
        try {
            if (param.args == null || param.args.length == 0) return;
            if (!(param.args[0] instanceof Long)) return;

            WakeInfo info = inspect(param.thisObject);
            if (info == null) return;
            Context ctx = currentContext();
            Config cfg = Config.get(ctx);
            if (shouldSkip(cfg, ctx) || !cfg.timeout) return;
            if (cfg.skipEssential && isEssentialTag(info.tag, cfg)) return;

            int sec = cfg.maxSecFor(currentPackage);
            long maxMs = sec * 1000L;
            long timeout = (Long) param.args[0];
            if (timeout <= 0L || timeout > maxMs) {
                param.args[0] = maxMs;
                String from = timeout <= 0L ? "sin timeout" : (timeout / 1000L) + "s";
                logClamp(info.tag, "timeout " + from + " -> " + sec + "s");
            }
        } catch (Throwable t) {
            // Never crash the target app.
        }
    }

    private static WakeInfo inspect(Object wl) {
        try {
            Object flagsObj = XposedHelpers.getObjectField(wl, "mFlags");
            if (!(flagsObj instanceof Integer)) return null;
            int flags = (Integer) flagsObj;

            if ((flags & PowerManager.PARTIAL_WAKE_LOCK) == 0) return null;
            int other = PowerManager.SCREEN_DIM_WAKE_LOCK
                    | PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                    | PowerManager.FULL_WAKE_LOCK
                    | PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK;
            if ((flags & other) != 0) return null;

            Object tagObj = XposedHelpers.getObjectField(wl, "mTag");
            String tag = tagObj == null ? "" : String.valueOf(tagObj).trim();
            if (tag.isEmpty()) return null;
            return new WakeInfo(tag);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isEssentialTag(String tag, Config cfg) {
        String lower = tag.toLowerCase(Locale.ROOT);
        String[] words = cfg.words != null && cfg.words.length > 0 ? cfg.words : DEFAULT_SKIP_WORDS;
        for (String word : words) {
            if (word != null && !word.isEmpty() && lower.contains(word)) return true;
        }
        return false;
    }

    private static void logClamp(String tag, String detail) {
        int n = CLAMP_LOGS.incrementAndGet();
        if (n <= 24) {
            String who = currentProcess != null && !currentProcess.equals(currentPackage) && !currentProcess.isEmpty()
                    ? currentPackage + "[" + currentProcess + "]" : currentPackage;
            XposedBridge.log(TAG + ": " + who + " wakelock [" + tag + "] " + detail);
        }
    }

    private static Context currentContext() {
        try {
            return AndroidAppHelper.currentApplication();
        } catch (Throwable t) {
            return null;
        }
    }

    private static String[] splitWords(String raw) {
        if (raw == null) return new String[0];
        String[] parts = raw.split("[,;\\s]+");
        List<String> out = new ArrayList<>();
        for (String p : parts) {
            String w = p.trim().toLowerCase(Locale.ROOT);
            if (!w.isEmpty() && !out.contains(w)) out.add(w);
        }
        return out.toArray(new String[0]);
    }

    private static final class WakeInfo {
        final String tag;

        WakeInfo(String tag) {
            this.tag = tag;
        }
    }

    private static final class AppOverride {
        Boolean enabled;
        Integer maxSec;
    }

    private static final class Config {
        boolean enabled = true;
        boolean clamp = true;
        boolean noarg = true;
        boolean timeout = true;
        boolean skipEssential = true;
        boolean screenOffOnly = ConfigStore.DEFAULT_SCREEN_OFF_ONLY;
        boolean skipAuxiliary = ConfigStore.DEFAULT_SKIP_AUXILIARY;
        int maxSec = ConfigStore.DEFAULT_MAX_SEC;
        String protectMode = ConfigStore.DEFAULT_PROTECT_MODE;
        String[] words = DEFAULT_SKIP_WORDS;
        Map<String, AppOverride> overrides = new HashMap<>();

        private static volatile Config cached;
        private static volatile long cachedAt;
        private static volatile boolean hasCache;
        private static volatile boolean loggedResult;
        private static volatile String lastSummary = "";

        static void invalidate() {
            hasCache = false;
            cached = null;
        }

        boolean isAppDisabled(String pkg) {
            AppOverride o = overrides.get(pkg);
            return o != null && o.enabled != null && !o.enabled;
        }

        int maxSecFor(String pkg) {
            AppOverride o = overrides.get(pkg);
            if (o != null && o.maxSec != null) {
                int v = o.maxSec;
                if (v < 15) v = 15;
                if (v > 300) v = 300;
                return v;
            }
            return maxSec;
        }

        static Config get(Context ctx) {
            long now = SystemClock.elapsedRealtime();
            Config c = cached;
            if (hasCache && c != null && (now - cachedAt) < CONFIG_CACHE_MS) {
                return c;
            }
            if (ctx == null) {
                if (hasCache && c != null) return c;
                Config d = defaults();
                return d;
            }
            try {
                ContentResolver cr = ctx.getContentResolver();
                Config n = new Config();
                n.enabled = GlobalConfig.getBool(cr, GlobalConfig.G_ENABLED, true);
                n.clamp = GlobalConfig.getBool(cr, GlobalConfig.G_CLAMP, true);
                n.noarg = GlobalConfig.getBool(cr, GlobalConfig.G_NOARG, true);
                n.timeout = GlobalConfig.getBool(cr, GlobalConfig.G_TIMEOUT, true);
                n.skipEssential = GlobalConfig.getBool(cr, GlobalConfig.G_SKIP_ESSENTIAL, true);
                n.screenOffOnly = GlobalConfig.getBool(cr, GlobalConfig.G_SCREEN_OFF_ONLY,
                        ConfigStore.DEFAULT_SCREEN_OFF_ONLY);
                n.skipAuxiliary = GlobalConfig.getBool(cr, GlobalConfig.G_SKIP_AUXILIARY,
                        ConfigStore.DEFAULT_SKIP_AUXILIARY);
                n.maxSec = clampSec(GlobalConfig.getInt(cr, GlobalConfig.G_MAX_SEC, ConfigStore.DEFAULT_MAX_SEC));
                n.protectMode = GlobalConfig.getString(cr, GlobalConfig.G_PROTECT_MODE,
                        ConfigStore.DEFAULT_PROTECT_MODE);
                String wordsRaw = GlobalConfig.getString(cr, GlobalConfig.G_PROTECTED_WORDS, "");
                String[] parsedWords = splitWords(wordsRaw);
                if (parsedWords.length == 0) parsedWords = DEFAULT_SKIP_WORDS;
                n.words = parsedWords;
                n.overrides = parseOverrides(GlobalConfig.getString(cr, GlobalConfig.G_APP_OVERRIDES,
                        ConfigStore.DEFAULT_APP_OVERRIDES));

                String summary = summary(n);
                boolean had = loggedResult;
                cached = n;
                cachedAt = now;
                hasCache = true;
                if (!had) {
                    loggedResult = true;
                    lastSummary = summary;
                    XposedBridge.log(TAG + ": config OK en " + currentPackage
                            + " (Settings.Global) " + summary);
                } else if (!summary.equals(lastSummary)) {
                    lastSummary = summary;
                    XposedBridge.log(TAG + ": config actualizada en " + currentPackage + " " + summary);
                }
                return n;
            } catch (Throwable t) {
                if (!loggedResult) {
                    loggedResult = true;
                    XposedBridge.log(TAG + ": config no disponible en " + currentPackage
                            + " (" + t + "); usando valores por defecto");
                }
                if (hasCache && c != null) return c;
                return defaults();
            }
        }

        private static String summary(Config n) {
            return "enabled=" + n.enabled + " clamp=" + n.clamp + " noarg=" + n.noarg
                    + " timeout=" + n.timeout + " max=" + n.maxSec + "s"
                    + " screenOffOnly=" + n.screenOffOnly + " skipAux=" + n.skipAuxiliary
                    + " words=" + n.words.length + " overrides=" + n.overrides.size();
        }

        private static int clampSec(int sec) {
            if (sec < 15) return 15;
            if (sec > 300) return 300;
            return sec;
        }

        private static Map<String, AppOverride> parseOverrides(String json) {
            Map<String, AppOverride> map = new HashMap<>();
            if (json == null || json.trim().isEmpty()) return map;
            try {
                JSONObject root = new JSONObject(json);
                Iterator<String> keys = root.keys();
                while (keys.hasNext()) {
                    String pkg = keys.next();
                    Object val = root.opt(pkg);
                    if (!(val instanceof JSONObject)) continue;
                    JSONObject o = (JSONObject) val;
                    AppOverride ao = new AppOverride();
                    if (o.has("enabled")) ao.enabled = o.optBoolean("enabled", true);
                    if (o.has("maxSec")) {
                        int s = o.optInt("maxSec", 0);
                        if (s > 0) ao.maxSec = clampSec(s);
                    }
                    if (ao.enabled != null || ao.maxSec != null) map.put(pkg, ao);
                }
            } catch (Throwable ignored) {
            }
            return map;
        }

        private static Config defaults() {
            Config n = new Config();
            n.words = DEFAULT_SKIP_WORDS;
            return n;
        }
    }
}
