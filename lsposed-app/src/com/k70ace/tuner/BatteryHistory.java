package com.k70ace.tuner;

import android.content.Context;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Historial diario muy pequeno de salud de bateria en files/battery_history.csv (max ~200 lineas). */
final class BatteryHistory {
    private static final String FILE_NAME = "battery_history.csv";
    private static final int MAX_LINES = 200;
    private static final long APPEND_INTERVAL_MS = 30L * 60L * 1000L;
    private static final Object LOCK = new Object();
    private static long lastAppendAt = 0L;
    private static boolean initialized = false;
    private static String cachedSummary = null;
    private static long cachedAt = 0L;

    private BatteryHistory() {
    }

    static void init(Context ctx) {
        synchronized (LOCK) {
            if (initialized || ctx == null) return;
            try {
                new File(ctx.getFilesDir(), FILE_NAME).getName();
                initialized = true;
            } catch (Throwable ignored) {
            }
        }
    }

    static void record(Context ctx, KsuController.Status st) {
        if (ctx == null || st == null || !st.ok || st.battery == null || st.battery.isEmpty()) return;
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            init(ctx);
            if (!initialized) return;
            if (lastAppendAt > 0L && now - lastAppendAt < APPEND_INTERVAL_MS) return;
            lastAppendAt = now;
            try {
                Map<String, String> b = st.battery;
                String line = now
                        + "|" + safe(b.get("capacity"))
                        + "|" + safe(b.get("status"))
                        + "|" + safe(b.get("temp_decic"))
                        + "|" + safe(b.get("health"))
                        + "|" + safe(b.get("cycle_count"))
                        + "|" + safe(b.get("charge_full_uah"))
                        + "|" + safe(b.get("charge_full_design_uah"))
                        + "|" + safe(b.get("salud_pct"))
                        + "|" + safe(b.get("charge_control_limit"))
                        + "|" + safe(b.get("charge_control_limit_max"))
                        + "|" + safe(b.get("current_now_ua"))
                        + "|" + safe(b.get("voltage_now_uv"));
                File f = new File(ctx.getFilesDir(), FILE_NAME);
                List<String> lines = new ArrayList<>();
                if (f.exists()) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
                    try {
                        String l;
                        while ((l = br.readLine()) != null) if (!l.trim().isEmpty()) lines.add(l);
                    } finally {
                        br.close();
                    }
                }
                lines.add(line);
                while (lines.size() > MAX_LINES) lines.remove(0);
                File tmp = new File(ctx.getFilesDir(), FILE_NAME + ".tmp");
                FileOutputStream out = new FileOutputStream(tmp, false);
                try {
                    for (String l : lines) out.write((l + "\n").getBytes("UTF-8"));
                } finally {
                    out.close();
                }
                if (!tmp.renameTo(f)) {
                    if (f.exists()) f.delete();
                    tmp.renameTo(f);
                }
                cachedSummary = null;
            } catch (Throwable ignored) {
            }
        }
    }

    static String summary(Context ctx) {
        if (ctx == null) return "";
        synchronized (LOCK) {
            init(ctx);
            long now = SystemClock.elapsedRealtime();
            if (cachedSummary != null && now - cachedAt < 15000L) return cachedSummary;
            try {
                File f = new File(ctx.getFilesDir(), FILE_NAME);
                if (!f.exists()) {
                    cachedSummary = "Historial: sin lecturas aun (se guarda cada 30 min con el monitor activo)";
                    cachedAt = now;
                    return cachedSummary;
                }
                List<String> lines = new ArrayList<>();
                BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
                try {
                    String l;
                    while ((l = br.readLine()) != null) if (!l.trim().isEmpty()) lines.add(l);
                } finally {
                    br.close();
                }
                if (lines.isEmpty()) {
                    cachedSummary = "Historial: sin lecturas aun";
                    cachedAt = now;
                    return cachedSummary;
                }
                String first = lines.get(0);
                String last = lines.get(lines.size() - 1);
                String saludFirst = field(first, 8);
                String saludLast = field(last, 8);
                String health = field(last, 4);
                String cycles = field(last, 5);
                String when = "";
                try {
                    long t = Long.parseLong(field(last, 0));
                    when = new SimpleDateFormat("dd/MM HH:mm", Locale.US).format(new Date(t));
                } catch (Throwable ignored) {
                }
                String trend = "-".equals(saludFirst) || "-".equals(saludLast) || saludFirst.isEmpty() || saludLast.isEmpty()
                        ? ""
                        : (saludFirst.equals(saludLast) ? " · salud estable " + saludLast + "%"
                        : " · salud " + saludFirst + "% -> " + saludLast + "%");
                cachedSummary = "Historial: " + lines.size() + " lectura(s) · " + when
                        + (health.isEmpty() || "-".equals(health) ? "" : " · " + health)
                        + (cycles.isEmpty() || "-".equals(cycles) ? "" : " · " + cycles + " ciclos")
                        + trend;
                cachedAt = now;
                return cachedSummary;
            } catch (Throwable t) {
                cachedSummary = "Historial: no se pudo leer";
                cachedAt = now;
                return cachedSummary;
            }
        }
    }

    private static String field(String line, int idx) {
        if (line == null) return "";
        String[] p = line.split("\\|", -1);
        return idx >= 0 && idx < p.length ? p[idx].trim() : "";
    }

    private static String safe(String v) {
        if (v == null) return "-";
        String s = v.replace("|", "/").trim();
        return s.isEmpty() ? "-" : s;
    }
}
