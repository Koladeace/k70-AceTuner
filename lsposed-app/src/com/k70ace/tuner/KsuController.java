package com.k70ace.tuner;

import android.content.Context;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Interaccion con el modulo KernelSU y con LSPosed mediante Root. */
final class KsuController {
    private static final String MODULE_DIR = "/data/adb/modules/k70_tuner";
    private static final String CTL = "sh /data/adb/modules/k70_tuner/k70ctl";
    private static final Pattern PKG = Pattern.compile("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");
    private static final String[] DEFAULT_SCOPE = new String[] {
            "com.facebook.katana", "com.facebook.orca", "com.instagram.android",
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill"
    };

    private KsuController() {
    }

    static final class Status {
        boolean ok = false;
        String error = "";
        String profile = "balanced";
        boolean coldMode = false;
        boolean coldManual = false;
        boolean coldAuto = false;
        final Map<String, String> sysctl = new LinkedHashMap<>();
        final Map<String, String> settings = new LinkedHashMap<>();
        final Map<String, String> battery = new LinkedHashMap<>();
        String wlanQdisc = "";
        String rmnetQdisc = "";
        String recentLog = "";
        String raw = "";
        String moduleVersion = "";
        int moduleVersionCode = 0;
        String updateJson = "";
        long fetchedAt = 0L;
    }

    static final class RootInfo {
        boolean ok = false;
        String error = "";
        final List<String> lspLines = new ArrayList<>();
        final List<String> tunerLines = new ArrayList<>();
        String moduleProp = "";
        boolean hasCpuTimes = false;
        long cpuTotal = 0L;
        long cpuIdle = 0L;
        float load1 = -1f;
        boolean hasForeground = false;
        String foregroundPkg = "";
    }

    static Status fetchStatus() {
        Status st = new Status();
        st.fetchedAt = System.currentTimeMillis();
        String cmd = "echo @@PROP@@; cat " + MODULE_DIR + "/module.prop 2>/dev/null; "
                + "echo @@STATUS@@; " + CTL + " status 2>&1";
        RootShell.Result r = RootShell.run(cmd, 15);
        if (r.timedOut) {
            st.error = "Tiempo de espera agotado al consultar Root";
            return st;
        }
        String out = r.output;
        int pProp = out.indexOf("@@PROP@@");
        int pStatus = out.indexOf("@@STATUS@@");
        if (pStatus < 0) {
            st.error = firstLine(out);
            if (st.error.isEmpty()) st.error = "Sin respuesta de Root (codigo " + r.code + ")";
            return st;
        }
        String propText = pProp >= 0 ? out.substring(pProp + 8, pStatus).trim() : "";
        String statusText = out.substring(pStatus + 10).trim();
        parseProp(st, propText);
        parseStatus(st, statusText);
        st.ok = !statusText.isEmpty() && (r.code == 0 || statusText.contains("Perfil:"));
        if (!st.ok && st.error.isEmpty()) {
            st.error = firstLine(out);
            if (st.error.isEmpty()) st.error = "El modulo KernelSU no respondio";
        }
        return st;
    }

    private static void parseProp(Status st, String prop) {
        if (prop == null) return;
        for (String line : prop.split("\n")) {
            String s = line.trim();
            if (s.startsWith("version=")) st.moduleVersion = s.substring(8).trim();
            else if (s.startsWith("versionCode=")) {
                try {
                    st.moduleVersionCode = Integer.parseInt(s.substring(12).trim());
                } catch (NumberFormatException ignored) {
                }
            } else if (s.startsWith("updateJson=")) st.updateJson = s.substring(11).trim();
        }
    }

    private static void parseStatus(Status st, String text) {
        st.raw = text;
        String section = "";
        StringBuilder logs = new StringBuilder();
        for (String line : text.split("\n")) {
            String s = line.trim();
            if (s.startsWith("Perfil:")) {
                String p = s.substring(7).trim();
                if (!p.isEmpty()) st.profile = p;
                continue;
            }
            if (s.equals("--- Sysctl ---")) { section = "sysctl"; continue; }
            if (s.startsWith("--- Qdisc wlan0")) { section = "wlan"; continue; }
            if (s.startsWith("--- Qdisc rmnet")) { section = "rmnet"; continue; }
            if (s.startsWith("--- Ajustes")) { section = "settings"; continue; }
            if (s.equals("--- Bateria ---")) { section = "battery"; continue; }
            if (s.startsWith("--- Log reciente")) { section = "log"; continue; }
            if (s.startsWith("---")) { section = ""; continue; }
            if (section.equals("log")) {
                logs.append(line).append('\n');
                continue;
            }
            if (section.equals("wlan") && !s.isEmpty() && st.wlanQdisc.isEmpty()) {
                st.wlanQdisc = s;
                continue;
            }
            if (section.equals("rmnet") && !s.isEmpty() && st.rmnetQdisc.isEmpty()) {
                st.rmnetQdisc = s;
                continue;
            }
            int eq = s.indexOf('=');
            if (eq > 0) {
                String k = s.substring(0, eq).trim();
                String v = s.substring(eq + 1).trim();
                if (section.equals("sysctl")) st.sysctl.put(k, v);
                else if (section.equals("settings")) {
                    st.settings.put(k, v);
                    if ("modo_frio".equals(k)) st.coldMode = "ON".equalsIgnoreCase(v);
                    else if ("modo_frio_manual".equals(k)) st.coldManual = "ON".equalsIgnoreCase(v);
                    else if ("modo_frio_auto".equals(k)) st.coldAuto = "ON".equalsIgnoreCase(v);
                } else if (section.equals("battery")) st.battery.put(k, v);
            }
        }
        st.recentLog = logs.toString().trim();
    }

    static RootShell.Result applyProfile(String profile) {
        String p = "battery".equals(profile) ? "battery" : "balanced";
        return RootShell.run(CTL + " " + p + " 2>&1", 25);
    }

    static RootShell.Result applyColdMode(boolean enabled) {
        return RootShell.run(CTL + " cold " + (enabled ? "on" : "off") + " 2>&1", 25);
    }

    static RootShell.Result applyColdAuto(boolean enabled) {
        return RootShell.run(CTL + " cold auto " + (enabled ? "on" : "off") + " 2>&1", 25);
    }

    static RootShell.Result fetchOriginal() {
        return RootShell.run(CTL + " orig 2>&1", 15);
    }

    static RootShell.Result networkDiag() {
        return RootShell.run(CTL + " netdiag 2>&1", 20);
    }

    static RootShell.Result networkRepair() {
        return RootShell.run(CTL + " netrepair 2>&1", 25);
    }

    static RootShell.Result restore() {
        return RootShell.run(CTL + " restore 2>&1", 25);
    }

    static RootShell.Result grantWriteSecureSettings(Context ctx) {
        RootShell.Result r = RootShell.run(
                "pm grant " + ctx.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS 2>&1", 15);
        return r;
    }

    /** Concede el appop de acceso de uso (para detectar juegos en primer plano sin Root por tick). */
    static RootShell.Result grantUsageStats(Context ctx) {
        return RootShell.run(
                "appops set " + ctx.getPackageName() + " GET_USAGE_STATS allow 2>&1", 15);
    }

    static boolean hasWriteSecureSettings(Context ctx) {
        try {
            return ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Reinicia las apps del alcance de LSPosed (y las de overrides) para aplicar la config al instante. */
    static List<String> forceStopScopeApps(Context ctx) {
        Set<String> extras = new LinkedHashSet<>();
        for (String pkg : parseOverridePackages(ctx)) {
            if (PKG.matcher(pkg).matches()) extras.add(pkg);
        }
        StringBuilder extraArgs = new StringBuilder();
        for (String e : extras) extraArgs.append(' ').append(e);

        String cmd = "db=/data/adb/lspd/config/modules_config.db; "
                + "lsp=\"\"; "
                + "if command -v sqlite3 >/dev/null 2>&1 && [ -f \"$db\" ]; then "
                + "lsp=$(sqlite3 \"$db\" \"select app_pkg_name from scope where module_pkg_name='com.k70ace.tuner';\" 2>/dev/null); "
                + "fi; "
                + "pkgs=\"$lsp com.facebook.katana com.facebook.orca com.instagram.android "
                + "com.zhiliaoapp.musically com.ss.android.ugc.trill" + extraArgs + "\"; "
                + "stopped=\"\"; "
                + "for p in $pkgs; do "
                + "case \"$p\" in *[!A-Za-z0-9_.]*|'') continue ;; esac; "
                + "if pm path \"$p\" >/dev/null 2>&1; then "
                + "am force-stop \"$p\" >/dev/null 2>&1 && stopped=\"$stopped $p\"; "
                + "fi; done; "
                + "echo \"@@STOPPED@@$stopped\"";
        RootShell.Result r = RootShell.run(cmd, 25);
        List<String> stopped = new ArrayList<>();
        for (String line : r.output.split("\n")) {
            int idx = line.indexOf("@@STOPPED@@");
            if (idx >= 0) {
                String rest = line.substring(idx + 11).trim();
                if (!rest.isEmpty()) {
                    for (String p : rest.split("\\s+")) {
                        if (!p.isEmpty()) stopped.add(p);
                    }
                }
            }
        }
        return stopped;
    }

    static List<String> parseOverridePackages(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            String json = ConfigStore.readString(ctx, ConfigStore.KEY_APP_OVERRIDES, ConfigStore.DEFAULT_APP_OVERRIDES);
            org.json.JSONObject obj = new org.json.JSONObject(json);
            java.util.Iterator<String> it = obj.keys();
            while (it.hasNext()) out.add(it.next());
        } catch (Throwable ignored) {
        }
        return out;
    }

    static RootInfo pollRootInfo() {
        return pollRootInfo(false);
    }

    static RootInfo pollRootInfo(boolean includeForeground) {
        RootInfo info = new RootInfo();
        String cmd = "echo @@CPU@@\n"
                + "head -n 1 /proc/stat 2>/dev/null\n"
                + "echo @@LOAD@@\n"
                + "cat /proc/loadavg 2>/dev/null\n"
                + "echo @@LSP@@\n"
                + "lsp=$(logcat -d -v threadtime -t 350 -s LSPosed-Bridge:V LSPosed:V Xposed:V XposedBridge:V K70Tuner:V '*:S' 2>/dev/null | grep -F K70Tuner | tail -n 25)\n"
                + "[ -n \"$lsp\" ] || lsp=$(logcat -d -v threadtime -t 1200 2>/dev/null | grep -F K70Tuner | tail -n 25)\n"
                + "echo \"$lsp\"\n"
                + "echo @@TUNER@@\n"
                + "tail -n 25 /data/adb/k70-tuner/tuner.log 2>/dev/null\n"
                + (includeForeground
                        ? "echo @@FG@@\n"
                        + "dumpsys activity activities 2>/dev/null | grep -m1 -E 'ResumedActivity|topResumedActivity' 2>/dev/null\n"
                        : "")
                + "echo @@PROP@@\n"
                + "cat " + MODULE_DIR + "/module.prop 2>/dev/null";
        RootShell.Result r = RootShell.run(cmd, 12);
        if (r.timedOut) {
            info.error = "Tiempo de espera agotado";
            return info;
        }
        String out = r.output;
        int iCpu = out.indexOf("@@CPU@@");
        int iLoad = out.indexOf("@@LOAD@@");
        int iLsp = out.indexOf("@@LSP@@");
        int iTuner = out.indexOf("@@TUNER@@");
        int iFg = out.indexOf("@@FG@@\n");
        int iProp = out.indexOf("@@PROP@@");
        if (iCpu >= 0 && iLoad > iCpu) {
            parseCpuLine(info, out.substring(iCpu + 7, iLoad));
        }
        if (iLoad >= 0 && (iLsp < 0 || iLsp > iLoad)) {
            parseLoad(info, out.substring(iLoad + 8, iLsp < 0 ? out.length() : iLsp));
        }
        if (iLsp < 0 || iTuner < 0 || iProp < 0) {
            info.error = firstLine(out);
            if (info.error.isEmpty()) info.error = "Root no disponible (codigo " + r.code + ")";
            return info;
        }
        int tunerEnd = iFg > iTuner && iFg < iProp ? iFg : iProp;
        String lspText = out.substring(iLsp + 7, iTuner);
        String tunerText = out.substring(iTuner + 9, tunerEnd);
        if (iFg > iTuner && iFg < iProp) {
            String fgText = out.substring(iFg + 7, iProp);
            parseForegroundLine(info, fgText);
        }
        String propText = out.substring(iProp + 8);
        for (String line : lspText.split("\n")) {
            String s = line.trim();
            if (!s.isEmpty() && s.contains("K70Tuner")) info.lspLines.add(s);
        }
        for (String line : tunerText.split("\n")) {
            String s = line.trim();
            if (!s.isEmpty()) info.tunerLines.add(s);
        }
        info.moduleProp = propText.trim();
        info.ok = r.code == 0 || info.lspLines.size() > 0 || !info.tunerLines.isEmpty();
        if (!info.ok && info.error.isEmpty()) info.error = firstLine(out);
        return info;
    }

    private static void parseForegroundLine(RootInfo info, String text) {
        if (text == null) return;
        for (String line : text.split("\n")) {
            int idx = line.indexOf("ResumedActivity");
            if (idx < 0) continue;
            String[] parts = line.substring(idx).trim().split("\\s+");
            for (int j = 0; j < parts.length - 1; j++) {
                String tok = parts[j];
                if (tok.length() > 1 && tok.charAt(0) == 'u' && Character.isDigit(tok.charAt(1))) {
                    String cmp = parts[j + 1];
                    int slash = cmp.indexOf('/');
                    if (slash > 0) {
                        info.foregroundPkg = cmp.substring(0, slash);
                        info.hasForeground = !info.foregroundPkg.isEmpty();
                        return;
                    }
                }
            }
        }
    }

    private static void parseCpuLine(RootInfo info, String text) {
        if (text == null) return;
        for (String line : text.split("\\n")) {
            String s = line.trim();
            if (!s.startsWith("cpu")) continue;
            String[] p = s.split("\\s+");
            if (p.length < 5) continue;
            long total = 0L;
            long idle = 0L;
            boolean valid = false;
            for (int i = 1; i < p.length && i <= 8; i++) {
                try {
                    long v = Long.parseLong(p[i]);
                    total += v;
                    if (i == 4 || i == 5) idle += v;
                    valid = true;
                } catch (NumberFormatException ignored) {
                }
            }
            if (valid && total > 0L) {
                info.hasCpuTimes = true;
                info.cpuTotal = total;
                info.cpuIdle = idle;
                return;
            }
        }
    }

    private static void parseLoad(RootInfo info, String text) {
        if (text == null) return;
        for (String line : text.split("\\n")) {
            String s = line.trim();
            if (s.isEmpty()) continue;
            try {
                info.load1 = Float.parseFloat(s.split("\\s+")[0]);
            } catch (Throwable ignored) {
            }
            return;
        }
    }

    private static String firstLine(String text) {
        if (text == null) return "";
        for (String line : text.split("\n")) {
            String s = line.trim();
            if (s.isEmpty() || s.startsWith("@@")) continue;
            return s.length() > 180 ? s.substring(0, 180) : s;
        }
        return "";
    }
}
