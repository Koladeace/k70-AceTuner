package com.k70ace.tuner;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Exportacion/importacion portable de configuracion y registro (JSON via selector de archivos). */
final class BackupManager {
    private static final String[] GLOBAL_BOOLS = new String[] {
            ConfigStore.KEY_ENABLED, ConfigStore.KEY_CLAMP, ConfigStore.KEY_NOARG,
            ConfigStore.KEY_TIMEOUT, ConfigStore.KEY_SKIP_ESSENTIAL,
            ConfigStore.KEY_SCREEN_OFF_ONLY, ConfigStore.KEY_SKIP_AUXILIARY
    };
    private static final String[] LOCAL_BOOLS = new String[] {
            ConfigStore.KEY_MONITOR_ENABLED, ConfigStore.KEY_MONITOR_SAVER,
            ConfigStore.KEY_AUTO_COLD, ConfigStore.KEY_NIGHT_MODE
    };

    private BackupManager() {
    }

    static String suggestedName() {
        return "k70-backup-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".json";
    }

    static String buildExportJson(Context ctx) {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "K70 Ace Tuner");
            root.put("version", Diagnostics.appVersion(ctx));
            root.put("exportedAt", System.currentTimeMillis());
            JSONObject cfg = new JSONObject();
            cfg.put(ConfigStore.KEY_ENABLED, ConfigStore.readBool(ctx, ConfigStore.KEY_ENABLED, true));
            cfg.put(ConfigStore.KEY_CLAMP, ConfigStore.readBool(ctx, ConfigStore.KEY_CLAMP, true));
            cfg.put(ConfigStore.KEY_NOARG, ConfigStore.readBool(ctx, ConfigStore.KEY_NOARG, true));
            cfg.put(ConfigStore.KEY_TIMEOUT, ConfigStore.readBool(ctx, ConfigStore.KEY_TIMEOUT, true));
            cfg.put(ConfigStore.KEY_SKIP_ESSENTIAL, ConfigStore.readBool(ctx, ConfigStore.KEY_SKIP_ESSENTIAL, true));
            cfg.put(ConfigStore.KEY_SCREEN_OFF_ONLY, ConfigStore.readBool(ctx, ConfigStore.KEY_SCREEN_OFF_ONLY, ConfigStore.DEFAULT_SCREEN_OFF_ONLY));
            cfg.put(ConfigStore.KEY_SKIP_AUXILIARY, ConfigStore.readBool(ctx, ConfigStore.KEY_SKIP_AUXILIARY, ConfigStore.DEFAULT_SKIP_AUXILIARY));
            cfg.put(ConfigStore.KEY_MAX_SEC, ConfigStore.clampSeconds(
                    ConfigStore.readInt(ctx, ConfigStore.KEY_MAX_SEC, ConfigStore.DEFAULT_MAX_SEC)));
            cfg.put(ConfigStore.KEY_PROTECT_MODE, ConfigStore.readString(ctx, ConfigStore.KEY_PROTECT_MODE, ConfigStore.DEFAULT_PROTECT_MODE));
            cfg.put(ConfigStore.KEY_PROTECTED_WORDS, ConfigStore.readString(ctx, ConfigStore.KEY_PROTECTED_WORDS, ConfigStore.DEFAULT_PROTECTED_WORDS));
            cfg.put(ConfigStore.KEY_APP_OVERRIDES, ConfigStore.readString(ctx, ConfigStore.KEY_APP_OVERRIDES, ConfigStore.DEFAULT_APP_OVERRIDES));
            SharedPreferences p = ConfigStore.prefs(ctx);
            cfg.put(ConfigStore.KEY_MONITOR_ENABLED, p.getBoolean(ConfigStore.KEY_MONITOR_ENABLED, true));
            cfg.put(ConfigStore.KEY_MONITOR_SAVER, p.getBoolean(ConfigStore.KEY_MONITOR_SAVER, true));
            cfg.put(ConfigStore.KEY_AUTO_COLD, p.getBoolean(ConfigStore.KEY_AUTO_COLD, false));
            cfg.put(ConfigStore.KEY_NIGHT_MODE, p.getBoolean(ConfigStore.KEY_NIGHT_MODE, true));
            cfg.put(ConfigStore.KEY_NIGHT_START, p.getInt(ConfigStore.KEY_NIGHT_START, -1));
            cfg.put(ConfigStore.KEY_NIGHT_END, p.getInt(ConfigStore.KEY_NIGHT_END, -1));
            root.put("config", cfg);

            JSONArray log = new JSONArray();
            for (MonitorState.LogEntry e : MonitorState.logSnapshot()) {
                String msg = e.message == null ? "" : e.message.replace("|", "/").replace("\n", " ").replace("\r", " ");
                log.put(e.time + "|" + e.level + "|" + e.source + "|" + msg);
            }
            root.put("log", log);
            return root.toString(2);
        } catch (Throwable t) {
            return "";
        }
    }

    static void writeExport(Context ctx, Uri uri) throws Exception {
        String json = buildExportJson(ctx);
        if (json == null || json.isEmpty()) throw new IllegalStateException("No se pudo preparar la copia");
        OutputStream out = ctx.getContentResolver().openOutputStream(uri);
        if (out == null) throw new IllegalStateException("No se pudo abrir el archivo");
        try {
            out.write(json.getBytes("UTF-8"));
        } finally {
            out.close();
        }
    }

    /** Devuelve un resumen legible o lanza una excepcion con el motivo. */
    static String importFromUri(Context ctx, Uri uri) throws Exception {
        InputStream in = ctx.getContentResolver().openInputStream(uri);
        if (in == null) throw new IllegalStateException("No se pudo abrir el archivo");
        StringBuilder sb = new StringBuilder();
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        } finally {
            in.close();
        }
        JSONObject root = new JSONObject(sb.toString());
        JSONObject cfg = root.optJSONObject("config");
        if (cfg == null) throw new IllegalArgumentException("El archivo no contiene configuracion K70 valida");
        int applied = 0;
        for (String key : GLOBAL_BOOLS) {
            if (cfg.has(key)) {
                ConfigStore.writeBool(ctx, key, cfg.optBoolean(key, true));
                applied++;
            }
        }
        if (cfg.has(ConfigStore.KEY_MAX_SEC)) {
            ConfigStore.writeInt(ctx, ConfigStore.KEY_MAX_SEC,
                    ConfigStore.clampSeconds(cfg.optInt(ConfigStore.KEY_MAX_SEC, ConfigStore.DEFAULT_MAX_SEC)));
            applied++;
        }
        if (cfg.has(ConfigStore.KEY_PROTECT_MODE)) {
            String mode = cfg.optString(ConfigStore.KEY_PROTECT_MODE, ConfigStore.DEFAULT_PROTECT_MODE);
            if (!"conservative".equals(mode) && !"strict".equals(mode) && !"custom".equals(mode)) {
                mode = ConfigStore.DEFAULT_PROTECT_MODE;
            }
            ConfigStore.writeString(ctx, ConfigStore.KEY_PROTECT_MODE, mode);
            applied++;
        }
        if (cfg.has(ConfigStore.KEY_PROTECTED_WORDS)) {
            String words = cfg.optString(ConfigStore.KEY_PROTECTED_WORDS, ConfigStore.DEFAULT_PROTECTED_WORDS);
            if (words.trim().isEmpty()) words = ConfigStore.DEFAULT_PROTECTED_WORDS;
            ConfigStore.writeString(ctx, ConfigStore.KEY_PROTECTED_WORDS, words);
            applied++;
        }
        if (cfg.has(ConfigStore.KEY_APP_OVERRIDES)) {
            String overrides = cfg.optString(ConfigStore.KEY_APP_OVERRIDES, ConfigStore.DEFAULT_APP_OVERRIDES);
            try {
                new JSONObject(overrides);
            } catch (Throwable t) {
                overrides = ConfigStore.DEFAULT_APP_OVERRIDES;
            }
            ConfigStore.writeString(ctx, ConfigStore.KEY_APP_OVERRIDES, overrides);
            applied++;
        }
        SharedPreferences.Editor ed = ConfigStore.prefs(ctx).edit();
        for (String key : LOCAL_BOOLS) {
            if (cfg.has(key)) {
                ed.putBoolean(key, cfg.optBoolean(key, false));
                applied++;
            }
        }
        if (cfg.has(ConfigStore.KEY_NIGHT_START)) {
            int s = cfg.optInt(ConfigStore.KEY_NIGHT_START, -1);
            if (s >= 0 && s < 24) ed.putInt(ConfigStore.KEY_NIGHT_START, s);
            else ed.remove(ConfigStore.KEY_NIGHT_START);
            applied++;
        }
        if (cfg.has(ConfigStore.KEY_NIGHT_END)) {
            int e = cfg.optInt(ConfigStore.KEY_NIGHT_END, -1);
            if (e >= 0 && e < 24) ed.putInt(ConfigStore.KEY_NIGHT_END, e);
            else ed.remove(ConfigStore.KEY_NIGHT_END);
            applied++;
        }
        ed.apply();

        int importedLog = 0;
        JSONArray log = root.optJSONArray("log");
        if (log != null && log.length() > 0) {
            LogFile.init(ctx);
            int start = Math.max(0, log.length() - 300);
            for (int i = start; i < log.length(); i++) {
                String raw = log.optString(i, "");
                String[] p = raw.split("\\|", 4);
                if (p.length < 4) continue;
                long time;
                try {
                    time = Long.parseLong(p[0]);
                } catch (Throwable t) {
                    continue;
                }
                LogFile.append(new MonitorState.LogEntry(time, p[1], p[2], p[3]));
                importedLog++;
            }
        }
        MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                "Copia importada: " + applied + " ajustes" + (importedLog > 0 ? " · " + importedLog + " lineas de registro" : ""));
        return "Copia importada: " + applied + " ajustes" + (importedLog > 0 ? " · " + importedLog + " lineas de registro" : "");
    }
}
