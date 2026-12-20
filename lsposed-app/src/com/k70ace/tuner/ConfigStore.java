package com.k70ace.tuner;

import android.content.Context;
import android.content.SharedPreferences;

final class ConfigStore {
    static final String PREFS = "k70_tuner_prefs";

    static final String KEY_ENABLED = "enabled";
    static final String KEY_CLAMP = "clamp_enabled";
    static final String KEY_NOARG = "clamp_noarg";
    static final String KEY_TIMEOUT = "clamp_timeout";
    static final String KEY_MAX_SEC = "max_seconds";
    static final String KEY_SKIP_ESSENTIAL = "skip_essential";

    static final int DEFAULT_MAX_SEC = 60;

    private ConfigStore() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String globalKey(String key) {
        return GlobalConfig.PREFIX + key;
    }

    /** Lee de Settings.Global si existe; si no, de las preferencias de la app. */
    static boolean readBool(Context context, String key, boolean def) {
        SharedPreferences p = prefs(context);
        if (!GlobalConfig.contains(context.getContentResolver(), globalKey(key))) {
            return p.getBoolean(key, def);
        }
        return GlobalConfig.getBool(context.getContentResolver(), globalKey(key), def);
    }

    static int readInt(Context context, String key, int def) {
        SharedPreferences p = prefs(context);
        if (!GlobalConfig.contains(context.getContentResolver(), globalKey(key))) {
            return p.getInt(key, def);
        }
        return GlobalConfig.getInt(context.getContentResolver(), globalKey(key), def);
    }

    /** Escribe en preferencias y en Settings.Global. Devuelve false si falta WRITE_SECURE_SETTINGS. */
    static boolean writeBool(Context context, String key, boolean value) {
        prefs(context).edit().putBoolean(key, value).apply();
        return GlobalConfig.putBool(context, globalKey(key), value);
    }

    static boolean writeInt(Context context, String key, int value) {
        prefs(context).edit().putInt(key, value).apply();
        return GlobalConfig.putInt(context, globalKey(key), value);
    }

    /** Migra las preferencias existentes a Settings.Global las claves que aun no esten. */
    static boolean migrateToGlobal(Context context) {
        SharedPreferences p = prefs(context);
        boolean ok = true;
        ok &= ensureBool(context, p, KEY_ENABLED, true);
        ok &= ensureBool(context, p, KEY_CLAMP, true);
        ok &= ensureBool(context, p, KEY_NOARG, true);
        ok &= ensureBool(context, p, KEY_TIMEOUT, true);
        ok &= ensureBool(context, p, KEY_SKIP_ESSENTIAL, true);
        ok &= ensureInt(context, p, KEY_MAX_SEC, DEFAULT_MAX_SEC);
        return ok;
    }

    private static boolean ensureBool(Context context, SharedPreferences p, String key, boolean def) {
        String gk = globalKey(key);
        if (GlobalConfig.contains(context.getContentResolver(), gk)) return true;
        return GlobalConfig.putBool(context, gk, p.getBoolean(key, def));
    }

    private static boolean ensureInt(Context context, SharedPreferences p, String key, int def) {
        String gk = globalKey(key);
        if (GlobalConfig.contains(context.getContentResolver(), gk)) return true;
        return GlobalConfig.putInt(context, gk, p.getInt(key, def));
    }
}
