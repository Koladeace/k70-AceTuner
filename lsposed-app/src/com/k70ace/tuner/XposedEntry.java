package com.k70ace.tuner;

import android.app.AndroidAppHelper;
import android.content.ContentResolver;
import android.content.Context;
import android.os.PowerManager;
import android.os.SystemClock;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class XposedEntry implements IXposedHookLoadPackage {
    private static final String TAG = "K70Tuner";

    private static final String[] SKIP_WORDS = new String[] {
            "call", "voip", "audio", "media", "phone", "telecom", "telephony",
            "location", "gps", "proximity", "bluetooth", "nfc", "wifi", "wlan",
            "hotspot", "camera", "recording", "ringtone", "radio", "modem", "sip", "incall", "outcall"
    };

    private static final AtomicInteger CLAMP_LOGS = new AtomicInteger(0);
    private static final long CONFIG_CACHE_MS = 60000L;
    private static volatile String currentPackage = "";

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (lpparam == null || lpparam.packageName == null) return;
        final String pkg = lpparam.packageName;
        if (isProtectedPackage(pkg)) return;
        currentPackage = pkg;

        try {
            final Class<?> wakeLock = XposedHelpers.findClass("android.os.PowerManager$WakeLock", lpparam.classLoader);
            if (wakeLock == null) return;

            int hooked = 0;

            // acquire() - presente en todas las versiones soportadas.
            hooked += hookIfExists(wakeLock, "acquire", new Class<?>[0], new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    handleAcquireNoArg(param);
                }
            });

            // acquire(long timeout)
            hooked += hookIfExists(wakeLock, "acquire", new Class<?>[] { long.class }, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    handleAcquireTimeout(param);
                }
            });

            // acquireUninterruptibly() - eliminado en Android 17 (API 37); solo en versiones antiguas.
            hooked += hookIfExists(wakeLock, "acquireUninterruptibly", new Class<?>[0], new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    handleAcquireUninterruptiblyNoArg(param);
                }
            });

            // acquireUninterruptibly(long timeout) - solo si existe en esta version de Android.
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

            XposedBridge.log(TAG + ": hooks instalados en " + pkg + " (" + hooked + " metodos)");

            // Diagnostico: leer la configuracion remota en cuanto la app tenga contexto.
            try {
                XposedHelpers.findAndHookMethod("android.app.Application", lpparam.classLoader, "attach", Context.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Config.get((Context) param.args[0]);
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

    private static void handleAcquireNoArg(XC_MethodHook.MethodHookParam param) {
        try {
            WakeInfo info = inspect(param.thisObject);
            if (info == null) return;
            Config cfg = Config.get(currentContext());
            if (!cfg.enabled || !cfg.clamp || !cfg.noarg) return;
            if (cfg.skipEssential && isEssentialTag(info.tag)) return;

            param.setResult(null);
            long ms = cfg.maxSec * 1000L;
            XposedHelpers.callMethod(param.thisObject, "acquire", ms);
            logClamp(info.tag, "acquire()->acquire(" + cfg.maxSec + "s)");
        } catch (Throwable t) {
            // Never crash the target app.
        }
    }

    private static void handleAcquireUninterruptiblyNoArg(XC_MethodHook.MethodHookParam param) {
        try {
            WakeInfo info = inspect(param.thisObject);
            if (info == null) return;
            Config cfg = Config.get(currentContext());
            if (!cfg.enabled || !cfg.clamp || !cfg.noarg) return;
            if (cfg.skipEssential && isEssentialTag(info.tag)) return;

            param.setResult(null);
            long ms = cfg.maxSec * 1000L;
            try {
                XposedHelpers.callMethod(param.thisObject, "acquireUninterruptibly", ms);
            } catch (Throwable missingOverload) {
                XposedHelpers.callMethod(param.thisObject, "acquire", ms);
            }
            logClamp(info.tag, "acquireUninterruptibly()->timeout(" + cfg.maxSec + "s)");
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
            Config cfg = Config.get(currentContext());
            if (!cfg.enabled || !cfg.clamp || !cfg.timeout) return;
            if (cfg.skipEssential && isEssentialTag(info.tag)) return;

            long maxMs = cfg.maxSec * 1000L;
            long timeout = (Long) param.args[0];
            if (timeout > maxMs) {
                param.args[0] = maxMs;
                logClamp(info.tag, "timeout " + (timeout / 1000L) + "s -> " + cfg.maxSec + "s");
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

            // Solo PARTIAL_WAKE_LOCK y que no tenga flags de pantalla/proximidad.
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

    private static boolean isEssentialTag(String tag) {
        String lower = tag.toLowerCase(Locale.ROOT);
        for (String word : SKIP_WORDS) {
            if (lower.contains(word)) return true;
        }
        return false;
    }

    private static void logClamp(String tag, String detail) {
        if (CLAMP_LOGS.incrementAndGet() <= 8) {
            XposedBridge.log(TAG + ": " + currentPackage + " wakelock [" + tag + "] " + detail);
        }
    }

    private static Context currentContext() {
        try {
            return AndroidAppHelper.currentApplication();
        } catch (Throwable t) {
            return null;
        }
    }

    private static final class WakeInfo {
        final String tag;

        WakeInfo(String tag) {
            this.tag = tag;
        }
    }

    private static final class Config {
        boolean enabled = true;
        boolean clamp = true;
        boolean noarg = true;
        boolean timeout = true;
        boolean skipEssential = true;
        int maxSec = ConfigStore.DEFAULT_MAX_SEC;

        private static volatile Config cached;
        private static volatile long cachedAt;
        private static volatile boolean hasCache;
        private static volatile boolean loggedResult;

        static Config get(Context ctx) {
            long now = SystemClock.elapsedRealtime();
            Config c = cached;
            if (hasCache && c != null && (now - cachedAt) < CONFIG_CACHE_MS) {
                return c;
            }
            if (ctx == null) {
                return c != null && hasCache ? c : defaults();
            }
            try {
                ContentResolver cr = ctx.getContentResolver();
                Config n = new Config();
                n.enabled = GlobalConfig.getBool(cr, GlobalConfig.G_ENABLED, true);
                n.clamp = GlobalConfig.getBool(cr, GlobalConfig.G_CLAMP, true);
                n.noarg = GlobalConfig.getBool(cr, GlobalConfig.G_NOARG, true);
                n.timeout = GlobalConfig.getBool(cr, GlobalConfig.G_TIMEOUT, true);
                n.skipEssential = GlobalConfig.getBool(cr, GlobalConfig.G_SKIP_ESSENTIAL, true);
                int sec = GlobalConfig.getInt(cr, GlobalConfig.G_MAX_SEC, ConfigStore.DEFAULT_MAX_SEC);
                if (sec < 15) sec = 15;
                if (sec > 300) sec = 300;
                n.maxSec = sec;
                cached = n;
                cachedAt = now;
                hasCache = true;
                if (!loggedResult) {
                    loggedResult = true;
                    XposedBridge.log(TAG + ": config OK en " + currentPackage
                            + " (Settings.Global) enabled=" + n.enabled + " clamp=" + n.clamp
                            + " max=" + n.maxSec + "s");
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

        private static Config defaults() {
            return new Config();
        }
    }
}
