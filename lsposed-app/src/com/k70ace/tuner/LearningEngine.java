package com.k70ace.tuner;

import android.content.Context;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.util.Calendar;
import java.util.Locale;

/**
 * Aprendizaje local muy ligero: acumula por franja horaria uso de pantalla, drenaje,
 * temperatura, red y cargas. Se guarda en files/learning.json cada ~5 min y sirve para
 * adaptar la ventana nocturna y mostrar recomendaciones sin gastar bateria ni Root.
 */
final class LearningEngine {
    static final int DEFAULT_NIGHT_START = 23;
    static final int DEFAULT_NIGHT_END = 7;

    private static final Object LOCK = new Object();
    private static final int H = 24;
    private static final String FILE_NAME = "learning.json";
    private static final long SAVE_INTERVAL_MS = 5L * 60L * 1000L;
    private static final long CACHE_MS = 30L * 1000L;

    private static final int[] n = new int[H];
    private static final int[] screenOnN = new int[H];
    private static final int[] chargingN = new int[H];
    private static final int[] drainN = new int[H];
    private static final float[] drainSum = new float[H];
    private static final int[] tempN = new int[H];
    private static final float[] tempSum = new float[H];
    private static final float[] tempMax = new float[H];
    private static final int[] wifiN = new int[H];
    private static final int[] cellN = new int[H];

    private static long totalSamples = 0L;
    private static long totalScreenOn = 0L;
    private static long totalCharging = 0L;
    private static long coveredMs = 0L;

    private static float lastPct = -1f;
    private static long lastTime = 0L;
    private static boolean lastCharging = false;

    private static boolean loaded = false;
    private static long lastSaveElapsed = 0L;
    private static long lastSavedWall = 0L;
    private static String cachedSummary = null;
    private static long cachedAt = 0L;

    private LearningEngine() {
    }

    static int hourOf(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c.get(Calendar.HOUR_OF_DAY);
    }

    private static void ensureLoadedLocked(Context ctx) {
        if (loaded || ctx == null) {
            if (ctx != null) loaded = true;
            return;
        }
        loaded = true;
        try {
            File f = new File(ctx.getFilesDir(), FILE_NAME);
            if (!f.exists()) return;
            StringBuilder sb = new StringBuilder();
            BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            try {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            } finally {
                br.close();
            }
            JSONObject root = new JSONObject(sb.toString());
            totalSamples = root.optLong("total", 0L);
            totalScreenOn = root.optLong("screenOnTotal", 0L);
            totalCharging = root.optLong("chargingTotal", 0L);
            coveredMs = root.optLong("coveredMs", 0L);
            lastSavedWall = root.optLong("savedAt", 0L);
            JSONArray arr = root.optJSONArray("h");
            if (arr != null) {
                for (int i = 0; i < H && i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    n[i] = o.optInt("n", 0);
                    screenOnN[i] = o.optInt("s", 0);
                    chargingN[i] = o.optInt("c", 0);
                    drainN[i] = o.optInt("dn", 0);
                    drainSum[i] = (float) o.optDouble("ds", 0.0);
                    tempN[i] = o.optInt("tn", 0);
                    tempSum[i] = (float) o.optDouble("ts", 0.0);
                    tempMax[i] = (float) o.optDouble("tm", 0.0);
                    wifiN[i] = o.optInt("wn", 0);
                    cellN[i] = o.optInt("mn", 0);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    static void record(Context ctx, MonitorState.Sample s) {
        if (s == null) return;
        long nowElapsed = SystemClock.elapsedRealtime();
        boolean doSave = false;
        synchronized (LOCK) {
            ensureLoadedLocked(ctx);
            int h = hourOf(s.time);
            if (h < 0 || h >= H) h = 0;
            n[h]++;
            if (s.screenOn) screenOnN[h]++;
            if (s.charging) chargingN[h]++;
            if (s.batteryTempC > -20f && s.batteryTempC < 90f) {
                tempN[h]++;
                tempSum[h] += s.batteryTempC;
                if (s.batteryTempC > tempMax[h]) tempMax[h] = s.batteryTempC;
            }
            String net = s.netType == null ? "" : s.netType;
            if (net.startsWith("WiFi")) wifiN[h]++;
            else if (net.startsWith("Datos")) cellN[h]++;

            if (lastTime > 0L) {
                long dt = s.time - lastTime;
                if (dt > 0L && dt <= 10L * 60L * 1000L) {
                    coveredMs += dt;
                    if (!s.charging && !lastCharging && lastPct >= 0f) {
                        float drop = lastPct - s.batteryPct;
                        if (drop > 0f && drop <= 8f) {
                            drainSum[h] += drop;
                            drainN[h]++;
                        }
                    }
                }
            }
            lastPct = s.batteryPct;
            lastTime = s.time;
            lastCharging = s.charging;
            totalSamples++;
            if (s.screenOn) totalScreenOn++;
            if (s.charging) totalCharging++;
            cachedSummary = null;
            if (ctx != null && (lastSaveElapsed == 0L || nowElapsed - lastSaveElapsed >= SAVE_INTERVAL_MS)) {
                lastSaveElapsed = nowElapsed;
                doSave = true;
            }
        }
        if (doSave) save(ctx);
    }

    static void save(Context ctx) {
        if (ctx == null) return;
        synchronized (LOCK) {
            ensureLoadedLocked(ctx);
            JSONObject root = new JSONObject();
            try {
                root.put("v", 1);
                root.put("total", totalSamples);
                root.put("screenOnTotal", totalScreenOn);
                root.put("chargingTotal", totalCharging);
                root.put("coveredMs", coveredMs);
                root.put("savedAt", System.currentTimeMillis());
                JSONArray arr = new JSONArray();
                for (int i = 0; i < H; i++) {
                    JSONObject o = new JSONObject();
                    o.put("n", n[i]);
                    o.put("s", screenOnN[i]);
                    o.put("c", chargingN[i]);
                    o.put("dn", drainN[i]);
                    o.put("ds", Math.round(drainSum[i] * 100f) / 100.0);
                    o.put("tn", tempN[i]);
                    o.put("ts", Math.round(tempSum[i] * 100f) / 100.0);
                    o.put("tm", Math.round(tempMax[i] * 10f) / 10.0);
                    o.put("wn", wifiN[i]);
                    o.put("mn", cellN[i]);
                    arr.put(o);
                }
                root.put("h", arr);
                File dir = ctx.getFilesDir();
                File tmp = new File(dir, FILE_NAME + ".tmp");
                File dst = new File(dir, FILE_NAME);
                FileOutputStream out = new FileOutputStream(tmp, false);
                try {
                    out.write(root.toString().getBytes("UTF-8"));
                } finally {
                    out.close();
                }
                if (!tmp.renameTo(dst)) {
                    if (dst.exists()) dst.delete();
                    tmp.renameTo(dst);
                }
                lastSavedWall = System.currentTimeMillis();
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean enoughDataLocked() {
        if (totalSamples < 900L || coveredMs < 4L * 60L * 60L * 1000L) return false;
        int hours = 0;
        for (int i = 0; i < H; i++) if (n[i] >= 20) hours++;
        return hours >= 18;
    }

    private static int[] customNightLocked(Context ctx) {
        if (ctx == null) return null;
        try {
            int s = ConfigStore.prefs(ctx).getInt(ConfigStore.KEY_NIGHT_START, -1);
            int e = ConfigStore.prefs(ctx).getInt(ConfigStore.KEY_NIGHT_END, -1);
            if (s >= 0 && s < 24 && e >= 0 && e < 24 && s != e) return new int[] { s, e };
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static int[] nightWindowLocked(Context ctx) {
        int[] custom = customNightLocked(ctx);
        if (custom != null) return custom;
        if (!enoughDataLocked()) return new int[] { DEFAULT_NIGHT_START, DEFAULT_NIGHT_END };
        int bestStart = DEFAULT_NIGHT_START;
        double bestScore = Double.MAX_VALUE;
        int[] starts = new int[] { 20, 21, 22, 23, 0, 1, 2 };
        for (int s : starts) {
            double score = 0.0;
            int used = 0;
            for (int k = 0; k < 8; k++) {
                int h = (s + k) % H;
                if (n[h] > 0) {
                    score += (double) screenOnN[h] / (double) n[h];
                    used++;
                } else {
                    score += 0.25;
                }
            }
            if (used == 0) continue;
            score /= 8.0;
            // Desempate suave hacia 23:00 para no cambiar de franja por ruido.
            int dist = Math.abs(s <= 2 ? s + 24 - DEFAULT_NIGHT_START : s - DEFAULT_NIGHT_START);
            score += dist * 0.0015;
            if (score < bestScore) {
                bestScore = score;
                bestStart = s;
            }
        }
        return new int[] { bestStart, (bestStart + 8) % H };
    }

    static int[] nightWindow(Context ctx) {
        synchronized (LOCK) {
            ensureLoadedLocked(ctx);
            return nightWindowLocked(ctx);
        }
    }

    static boolean nightLearned(Context ctx) {
        synchronized (LOCK) {
            ensureLoadedLocked(ctx);
            if (customNightLocked(ctx) != null) return false;
            return enoughDataLocked();
        }
    }

    static boolean isNightHour(Context ctx, long millis) {
        int[] w = nightWindow(ctx);
        int h = hourOf(millis);
        if (w[0] == w[1]) return false;
        if (w[0] < w[1]) return h >= w[0] && h < w[1];
        return h >= w[0] || h < w[1];
    }

    static void invalidate() {
        synchronized (LOCK) {
            cachedSummary = null;
        }
    }

    static String summary(Context ctx) {
        synchronized (LOCK) {
            ensureLoadedLocked(ctx);
            long now = SystemClock.elapsedRealtime();
            if (cachedSummary != null && now - cachedAt < CACHE_MS) return cachedSummary;
            StringBuilder sb = new StringBuilder();
            long hours = coveredMs / 3600000L;
            long mins = (coveredMs % 3600000L) / 60000L;
            sb.append("Aprendizaje local: ").append(hours).append(" h ").append(mins).append(" min registrados");
            if (ctx != null && lastSavedWall > 0L && totalSamples > 0L) sb.append(" · guardado");
            sb.append('\n');
            int[] w = nightWindowLocked(ctx);
            sb.append("Ventana nocturna ").append(nightLearned(ctx) ? "aprendida" : "por defecto")
                    .append(": ").append(fmtHour(w[0])).append("–").append(fmtHour(w[1])).append('\n');

            if (totalSamples < 30L) {
                sb.append("Aun recopilando datos para recomendaciones.");
                cachedSummary = sb.toString();
                cachedAt = now;
                return cachedSummary;
            }
            // Franja con mas uso de pantalla (con datos suficientes).
            int topUseH = -1;
            double topUse = 0.0;
            int topDrainH = -1;
            double topDrain = 0.0;
            int topTempH = -1;
            double topTemp = -100.0;
            int topChargeH = -1;
            int topCharge = 0;
            long wifiTotal = 0L, cellTotal = 0L;
            for (int i = 0; i < H; i++) {
                wifiTotal += wifiN[i];
                cellTotal += cellN[i];
                if (n[i] >= 15) {
                    double r = (double) screenOnN[i] / (double) n[i];
                    if (r > topUse) {
                        topUse = r;
                        topUseH = i;
                    }
                }
                if (drainN[i] >= 5) {
                    double d = drainSum[i] / drainN[i];
                    if (d > topDrain) {
                        topDrain = d;
                        topDrainH = i;
                    }
                }
                if (tempN[i] >= 10) {
                    double t = tempSum[i] / tempN[i];
                    if (t > topTemp) {
                        topTemp = t;
                        topTempH = i;
                    }
                }
                if (chargingN[i] > topCharge) {
                    topCharge = chargingN[i];
                    topChargeH = i;
                }
            }
            int recs = 0;
            if (topUseH >= 0) {
                sb.append("• Uso con pantalla encendida: ").append(fmtHour(topUseH)).append(" (")
                        .append(Math.round(topUse * 100f)).append("% de la franja)\n");
                recs++;
            }
            if (topDrainH >= 0) {
                sb.append("• Mayor drenaje medio: ").append(fmtHour(topDrainH)).append(" (")
                        .append(String.format(Locale.US, "%.1f", topDrain)).append(" %/muestra)\n");
                recs++;
            }
            if (topTempH >= 0 && topTemp >= 36.0) {
                sb.append("• Temperatura media mas alta: ").append(fmtHour(topTempH)).append(" (")
                        .append(String.format(Locale.US, "%.1f C", topTemp)).append(")\n");
                recs++;
            }
            if (topChargeH >= 0 && topCharge >= 15 && recs < 4) {
                sb.append("• Cargas habituales: ").append(fmtHour(topChargeH))
                        .append(" (el modo frio automatico se pausa al cargar)\n");
                recs++;
            }
            if (wifiTotal + cellTotal > 0 && recs < 4) {
                sb.append("• Red: WiFi ").append(Math.round(100f * wifiTotal / (wifiTotal + cellTotal)))
                        .append("% · Datos ").append(Math.round(100f * cellTotal / (wifiTotal + cellTotal))).append('%');
            }
            cachedSummary = sb.toString().trim();
            cachedAt = now;
            return cachedSummary;
        }
    }

    private static String fmtHour(int h) {
        return String.format(Locale.US, "%02d:00", (h % 24 + 24) % 24);
    }
}
