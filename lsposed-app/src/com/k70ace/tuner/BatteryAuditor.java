package com.k70ace.tuner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Auditor de consumo bajo demanda: ejecuta dumpsys batterystats --checked --checkin con Root
 * y resume el consumo estimado por app. Nunca se ejecuta en segundo plano.
 */
final class BatteryAuditor {
    static final class Entry {
        int uid;
        String pkg;
        double mah;
        double secondaryMah;
    }

    static final class Report {
        final List<Entry> apps = new ArrayList<>();
        final Map<String, Double> global = new LinkedHashMap<>();
        double totalAppsMah = 0.0;
        double totalSystemMah = 0.0;
        int mappedUids = 0;
    }

    private BatteryAuditor() {
    }

    static Report parseCheckin(String text) {
        Report r = new Report();
        if (text == null || text.isEmpty()) return r;
        Map<Integer, String> uidMap = new LinkedHashMap<>();
        Map<Integer, double[]> pwi = new LinkedHashMap<>();
        String[] lines = text.split("\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (!line.startsWith("9,")) continue;
            String[] p = line.split(",", -1);
            if (p.length < 6) continue;
            if ("i".equals(p[2]) && "uid".equals(p[3]) && p.length >= 6) {
                try {
                    int uid = Integer.parseInt(p[4].trim());
                    String pkg = p[5].trim();
                    if (!pkg.isEmpty() && !uidMap.containsKey(uid)) uidMap.put(uid, pkg);
                } catch (Throwable ignored) {
                }
                continue;
            }
            if (!"l".equals(p[2]) || !"pwi".equals(p[3])) continue;
            if ("uid".equals(p[4]) && p.length >= 8) {
                try {
                    int uid = Integer.parseInt(p[1].trim());
                    double mah = parseDouble(p[5]);
                    double sec = parseDouble(p[7]);
                    if (uid == 0) continue;
                    double[] cur = pwi.get(uid);
                    if (cur == null) {
                        pwi.put(uid, new double[] { mah, sec });
                    } else {
                        cur[0] += mah;
                        cur[1] += sec;
                    }
                } catch (Throwable ignored) {
                }
            } else if ("0".equals(p[1].trim())) {
                try {
                    String cat = p[4].trim();
                    if (cat.isEmpty() || "uid".equals(cat) || "???".equals(cat)) continue;
                    double mah = parseDouble(p[5]);
                    Double old = r.global.get(cat);
                    r.global.put(cat, old == null ? mah : old + mah);
                } catch (Throwable ignored) {
                }
            }
        }
        r.mappedUids = uidMap.size();
        for (Map.Entry<Integer, double[]> e : pwi.entrySet()) {
            int uid = e.getKey();
            double mah = e.getValue()[0];
            double sec = e.getValue()[1];
            Entry en = new Entry();
            en.uid = uid;
            en.mah = mah;
            en.secondaryMah = sec;
            if (uid < 10000) {
                en.pkg = "Sistema (uid " + uid + ")";
                r.totalSystemMah += mah;
            } else {
                String pkg = uidMap.get(uid);
                en.pkg = pkg == null || pkg.isEmpty() ? ("uid " + uid) : pkg;
                r.apps.add(en);
                r.totalAppsMah += mah;
            }
        }
        Collections.sort(r.apps, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                return Double.compare(b.mah, a.mah);
            }
        });
        return r;
    }

    private static double parseDouble(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Throwable t) {
            return 0.0;
        }
    }

    static String audit() {
        RootShell.Result r = RootShell.run("dumpsys batterystats --charged --checkin 2>/dev/null", 25);
        if (r.timedOut) return "Tiempo de espera agotado ejecutando dumpsys batterystats con Root.";
        String out = r.output;
        if (out == null || out.trim().isEmpty() || out.indexOf("9,0,i,") < 0) {
            RootShell.Result r2 = RootShell.run("dumpsys batterystats --checkin 2>/dev/null", 25);
            if (r2.timedOut) return "Tiempo de espera agotado ejecutando dumpsys batterystats con Root.";
            if (out == null || out.trim().isEmpty() || (r2.output != null && r2.output.indexOf("9,0,i,") >= 0)) {
                out = r2.output;
            }
        }
        if (out == null || out.trim().isEmpty()) {
            return "No se pudo leer batterystats con Root" + (r.code != 0 ? " (codigo " + r.code + ")" : "") + ".";
        }
        Report rep = parseCheckin(out);
        if (rep.apps.isEmpty() && rep.global.isEmpty()) {
            String first = "";
            for (String line : out.split("\n")) {
                String s = line.trim();
                if (!s.isEmpty()) {
                    first = s.length() > 120 ? s.substring(0, 120) : s;
                    break;
                }
            }
            return "batterystats no devolvio datos parseables" + (first.isEmpty() ? "." : ": " + first);
        }
        return format(rep);
    }

    static String format(Report rep) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== Auditor de consumo (estimado por Android) ===\n");
        sb.append("Datos de dumpsys batterystats; util como diagnostico bajo demanda.\n\n");
        if (!rep.global.isEmpty()) {
            sb.append("--- Global ---\n");
            appendGlobal(sb, rep.global, "scrn", "pantalla");
            appendGlobal(sb, rep.global, "cpu", "CPU");
            appendGlobal(sb, rep.global, "cell", "radio movil");
            appendGlobal(sb, rep.global, "wifi", "WiFi");
            appendGlobal(sb, rep.global, "gnss", "GPS/GNSS");
            appendGlobal(sb, rep.global, "audio", "audio");
            appendGlobal(sb, rep.global, "video", "video");
            appendGlobal(sb, rep.global, "sensors", "sensores");
            sb.append('\n');
        }
        sb.append(String.format(Locale.US, "Apps: %.1f mAh estimados en %d apps · Sistema: %.1f mAh\n",
                rep.totalAppsMah, rep.apps.size(), rep.totalSystemMah));
        if (rep.apps.isEmpty()) {
            sb.append("Sin consumo por app en este volcado.\n");
            return sb.toString();
        }
        sb.append("--- Apps con mayor consumo ---\n");
        int max = Math.min(15, rep.apps.size());
        for (int i = 0; i < max; i++) {
            Entry e = rep.apps.get(i);
            double pct = rep.totalAppsMah > 0 ? e.mah * 100.0 / rep.totalAppsMah : 0.0;
            sb.append(String.format(Locale.US, "%2d. %s (%s): %.1f mAh (%.1f%%)\n",
                    i + 1, shortName(e.pkg), e.pkg, e.mah, pct));
        }
        sb.append("\nSugerencia: revisa las apps mas consumidoras en Ajustes de bateria de HyperOS;");
        sb.append(" si solo gastan en segundo plano, anade las interesadas al alcance de LSPosed y reinicia.\n");
        return sb.toString();
    }

    private static void appendGlobal(StringBuilder sb, Map<String, Double> map, String key, String label) {
        Double v = map.get(key);
        if (v == null || v <= 0) return;
        sb.append(label).append(": ").append(String.format(Locale.US, "%.1f mAh", v)).append('\n');
    }

    private static String shortName(String pkg) {
        if (pkg == null) return "?";
        int dot = pkg.lastIndexOf('.');
        return dot >= 0 && pkg.length() - dot > 1 ? pkg.substring(dot + 1) : pkg;
    }
}
