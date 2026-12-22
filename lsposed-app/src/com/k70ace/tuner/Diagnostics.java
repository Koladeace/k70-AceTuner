package com.k70ace.tuner;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;

import java.util.List;
import java.util.Locale;

/** Recopila estado real del permiso, configuracion, modulo y ultimos recortes. */
final class Diagnostics {
    private Diagnostics() {
    }

    static String appVersion(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName == null ? "?" : pi.versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    static long appVersionCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) return pi.getLongVersionCode();
            return pi.versionCode;
        } catch (Throwable t) {
            return 0L;
        }
    }

    static boolean hasPostNotifications(Context ctx) {
        if (Build.VERSION.SDK_INT < 33) return true;
        try {
            return ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean ignoringBatteryOptimizations(Context ctx) {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    static String readableLspLine(String line) {
        if (line == null) return "";
        int idx = line.lastIndexOf("K70Tuner:");
        String msg = idx >= 0 ? line.substring(idx + 9).trim() : line.trim();
        if (msg.startsWith(":")) msg = msg.substring(1).trim();
        String time = "";
        String[] parts = line.trim().split("\\s+");
        if (parts.length >= 2 && parts[0].contains("-") && parts[1].contains(":")) {
            time = parts[1];
            int dot = time.indexOf('.');
            if (dot > 0) time = time.substring(0, dot);
        }
        return time.isEmpty() ? msg : time + "  " + msg;
    }

    static String recentWakelockEvents(int max) {
        List<MonitorState.LogEntry> all = MonitorState.logSnapshot();
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (int i = all.size() - 1; i >= 0 && count < max; i--) {
            MonitorState.LogEntry e = all.get(i);
            if (!MonitorState.SRC_WAKELOCK.equals(e.source)) continue;
            sb.insert(0, MonitorState.formatDateTime(e.time) + "  [" + e.level + "] " + e.message + "\n");
            count++;
        }
        if (sb.length() == 0) return "(Sin eventos de wakelock todavia)\n";
        return sb.toString();
    }

    static String buildReport(Context ctx) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== K70 Ace Tuner · diagnostico ===\n");
        sb.append("App: v").append(appVersion(ctx)).append(" (").append(appVersionCode(ctx)).append(")\n");
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT)
                .append(") · ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        sb.append("WRITE_SECURE_SETTINGS: ")
                .append(KsuController.hasWriteSecureSettings(ctx) ? "OK" : "FALTA").append('\n');
        sb.append("Monitor: ").append(MonitorState.serviceRunning ? "activo" : "detenido").append('\n');
        sb.append("Notificaciones: ").append(hasPostNotifications(ctx) ? "OK" : "denegadas").append('\n');
        sb.append("Ignorar optimizacion de bateria: ")
                .append(ignoringBatteryOptimizations(ctx) ? "SI" : "NO").append("\n\n");

        sb.append("--- Configuracion efectiva (Settings.Global) ---\n");
        appendBool(sb, ctx, ConfigStore.KEY_ENABLED, true);
        appendBool(sb, ctx, ConfigStore.KEY_CLAMP, true);
        appendBool(sb, ctx, ConfigStore.KEY_NOARG, true);
        appendBool(sb, ctx, ConfigStore.KEY_TIMEOUT, true);
        appendBool(sb, ctx, ConfigStore.KEY_SKIP_ESSENTIAL, true);
        appendBool(sb, ctx, ConfigStore.KEY_SCREEN_OFF_ONLY, ConfigStore.DEFAULT_SCREEN_OFF_ONLY);
        appendBool(sb, ctx, ConfigStore.KEY_SKIP_AUXILIARY, ConfigStore.DEFAULT_SKIP_AUXILIARY);
        int sec = ConfigStore.clampSeconds(ConfigStore.readInt(ctx, ConfigStore.KEY_MAX_SEC, ConfigStore.DEFAULT_MAX_SEC));
        sb.append("max_seconds=").append(sec).append('\n');
        sb.append("protect_mode=").append(ConfigStore.readString(ctx, ConfigStore.KEY_PROTECT_MODE, ConfigStore.DEFAULT_PROTECT_MODE)).append('\n');
        sb.append("protected_words=").append(ConfigStore.readString(ctx, ConfigStore.KEY_PROTECTED_WORDS, ConfigStore.DEFAULT_PROTECTED_WORDS)).append('\n');
        sb.append("app_overrides=").append(ConfigStore.readString(ctx, ConfigStore.KEY_APP_OVERRIDES, ConfigStore.DEFAULT_APP_OVERRIDES)).append("\n\n");

        sb.append("--- Modulo KernelSU ---\n");
        sb.append("version=").append(MonitorState.moduleVersion.isEmpty() ? "?" : MonitorState.moduleVersion)
                .append(" (").append(MonitorState.moduleVersionCode).append(")\n");
        sb.append("updateJson=").append(MonitorState.moduleUpdateJson).append('\n');
        KsuController.Status st = MonitorState.ksuStatus;
        if (st != null) {
            sb.append("estado=").append(st.ok ? "OK" : "ERROR: " + st.error).append('\n');
            if (st.ok) {
                sb.append("perfil=").append(st.profile).append('\n');
                sb.append("sysctl=").append(st.sysctl).append('\n');
                sb.append("qdisc_wlan0=").append(st.wlanQdisc).append('\n');
                sb.append("globales=").append(st.settings).append('\n');
                sb.append("modo_frio=").append(st.coldMode ? "ON" : "OFF")
                        .append(" manual=").append(st.coldManual ? "ON" : "OFF")
                        .append(" auto=").append(st.coldAuto ? "ON" : "OFF").append('\n');
                sb.append("bateria=").append(st.battery).append('\n');
            }
        } else {
            sb.append("estado=(sin consultar)\n");
        }
        sb.append("auto_cold_app=").append(ConfigStore.isAutoColdEnabled(ctx) ? 1 : 0).append('\n');
        sb.append("night_mode_app=").append(ConfigStore.isNightModeEnabled(ctx) ? 1 : 0).append('\n');
        sb.append("night_window=").append(LearningEngine.nightWindow(ctx)[0]).append('-')
                .append(LearningEngine.nightWindow(ctx)[1]).append('\n');
        sb.append(BatteryHistory.summary(ctx)).append('\n');
        sb.append('\n');

        sb.append("--- LSPosed / wakelocks ---\n");
        sb.append("apps_con_hooks=").append(MonitorState.hookedPackages()).append('\n');
        sb.append(recentWakelockEvents(25));
        return sb.toString();
    }

    private static void appendBool(StringBuilder sb, Context ctx, String key, boolean def) {
        sb.append("k70_tuner_").append(key).append('=')
                .append(ConfigStore.readBool(ctx, key, def) ? 1 : 0).append('\n');
    }

    static String memorySummary(Context ctx) {
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            if (am != null) am.getMemoryInfo(mi);
            return String.format(Locale.US, "%.1f GB", mi.totalMem / 1073741824.0);
        } catch (Throwable t) {
            return "?";
        }
    }
}
