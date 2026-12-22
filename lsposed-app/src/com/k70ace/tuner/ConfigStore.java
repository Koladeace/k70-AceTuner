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
    static final String KEY_SCREEN_OFF_ONLY = "screen_off_only";
    static final String KEY_SKIP_AUXILIARY = "skip_auxiliary";
    static final String KEY_PROTECT_MODE = "protect_mode";
    static final String KEY_PROTECTED_WORDS = "protected_words";
    static final String KEY_APP_OVERRIDES = "app_overrides";

    /** Preferencia local de la app (no se comparte con las apps enganchadas). */
    static final String KEY_MONITOR_ENABLED = "monitor_enabled";
    static final String KEY_MONITOR_SAVER = "monitor_saver";
    static final String KEY_AUTO_COLD = "auto_cold";
    static final String KEY_NIGHT_MODE = "night_mode";
    static final String KEY_NIGHT_START = "night_start";
    static final String KEY_NIGHT_END = "night_end";
    static final String KEY_LAST_CLEAN_VERSION = "last_clean_version";
    static final String KEY_MONITOR_LAST_SEEN = "monitor_last_seen";
    static final String KEY_AUTO_CHECK_UPDATES = "auto_check_updates";
    static final String KEY_LAST_AUTO_CHECK = "last_auto_check";
    static final String KEY_LAST_NOTIFIED_UPDATE = "last_notified_update";

    static final int DEFAULT_MAX_SEC = 60;
    static final boolean DEFAULT_SCREEN_OFF_ONLY = false;
    static final boolean DEFAULT_SKIP_AUXILIARY = true;
    static final String DEFAULT_PROTECT_MODE = "conservative";
    static final String DEFAULT_APP_OVERRIDES = "{}";

    static final String DEFAULT_PROTECTED_WORDS =
            "call,voip,audio,media,phone,telecom,telephony,"
            + "location,gps,proximity,bluetooth,nfc,wifi,wlan,"
            + "hotspot,camera,recording,ringtone,radio,modem,sip,incall,outcall";

    static final String STRICT_PROTECTED_WORDS = DEFAULT_PROTECTED_WORDS
            + ",alarm,job,sync,notification,push,message,messaging,chat,"
            + "upload,download,backup,update,account,authenticator,webrtc,rtc,"
            + "im,voicemail,sms,mms,data";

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

    static String readString(Context context, String key, String def) {
        SharedPreferences p = prefs(context);
        if (!GlobalConfig.contains(context.getContentResolver(), globalKey(key))) {
            return p.getString(key, def);
        }
        return GlobalConfig.getString(context.getContentResolver(), globalKey(key), def);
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

    static boolean writeString(Context context, String key, String value) {
        prefs(context).edit().putString(key, value).apply();
        return GlobalConfig.putString(context, globalKey(key), value);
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
        ok &= ensureBool(context, p, KEY_SCREEN_OFF_ONLY, DEFAULT_SCREEN_OFF_ONLY);
        ok &= ensureBool(context, p, KEY_SKIP_AUXILIARY, DEFAULT_SKIP_AUXILIARY);
        ok &= ensureString(context, p, KEY_PROTECT_MODE, DEFAULT_PROTECT_MODE);
        ok &= ensureString(context, p, KEY_PROTECTED_WORDS, DEFAULT_PROTECTED_WORDS);
        ok &= ensureString(context, p, KEY_APP_OVERRIDES, DEFAULT_APP_OVERRIDES);
        return ok;
    }

    /** Fuerza el volcado de todas las preferencias locales a Settings.Global. */
    static boolean syncLocalToGlobal(Context context) {
        SharedPreferences p = prefs(context);
        boolean ok = true;
        ok &= GlobalConfig.putBool(context, globalKey(KEY_ENABLED), p.getBoolean(KEY_ENABLED, true));
        ok &= GlobalConfig.putBool(context, globalKey(KEY_CLAMP), p.getBoolean(KEY_CLAMP, true));
        ok &= GlobalConfig.putBool(context, globalKey(KEY_NOARG), p.getBoolean(KEY_NOARG, true));
        ok &= GlobalConfig.putBool(context, globalKey(KEY_TIMEOUT), p.getBoolean(KEY_TIMEOUT, true));
        ok &= GlobalConfig.putBool(context, globalKey(KEY_SKIP_ESSENTIAL), p.getBoolean(KEY_SKIP_ESSENTIAL, true));
        ok &= GlobalConfig.putInt(context, globalKey(KEY_MAX_SEC), clampSeconds(p.getInt(KEY_MAX_SEC, DEFAULT_MAX_SEC)));
        ok &= GlobalConfig.putBool(context, globalKey(KEY_SCREEN_OFF_ONLY), p.getBoolean(KEY_SCREEN_OFF_ONLY, DEFAULT_SCREEN_OFF_ONLY));
        ok &= GlobalConfig.putBool(context, globalKey(KEY_SKIP_AUXILIARY), p.getBoolean(KEY_SKIP_AUXILIARY, DEFAULT_SKIP_AUXILIARY));
        ok &= GlobalConfig.putString(context, globalKey(KEY_PROTECT_MODE), p.getString(KEY_PROTECT_MODE, DEFAULT_PROTECT_MODE));
        ok &= GlobalConfig.putString(context, globalKey(KEY_PROTECTED_WORDS), p.getString(KEY_PROTECTED_WORDS, DEFAULT_PROTECTED_WORDS));
        ok &= GlobalConfig.putString(context, globalKey(KEY_APP_OVERRIDES), p.getString(KEY_APP_OVERRIDES, DEFAULT_APP_OVERRIDES));
        return ok;
    }

    static boolean resetDefaults(Context context) {
        SharedPreferences.Editor e = prefs(context).edit();
        e.putBoolean(KEY_ENABLED, true);
        e.putBoolean(KEY_CLAMP, true);
        e.putBoolean(KEY_NOARG, true);
        e.putBoolean(KEY_TIMEOUT, true);
        e.putBoolean(KEY_SKIP_ESSENTIAL, true);
        e.putInt(KEY_MAX_SEC, DEFAULT_MAX_SEC);
        e.putBoolean(KEY_SCREEN_OFF_ONLY, DEFAULT_SCREEN_OFF_ONLY);
        e.putBoolean(KEY_SKIP_AUXILIARY, DEFAULT_SKIP_AUXILIARY);
        e.putString(KEY_PROTECT_MODE, DEFAULT_PROTECT_MODE);
        e.putString(KEY_PROTECTED_WORDS, DEFAULT_PROTECTED_WORDS);
        e.putString(KEY_APP_OVERRIDES, DEFAULT_APP_OVERRIDES);
        e.apply();
        return syncLocalToGlobal(context);
    }

    static int clampSeconds(int sec) {
        if (sec < 15) return 15;
        if (sec > 300) return 300;
        return sec;
    }

    static boolean isMonitorEnabled(Context context) {
        return prefs(context).getBoolean(KEY_MONITOR_ENABLED, true);
    }

    static void setMonitorEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_MONITOR_ENABLED, enabled).apply();
    }

    static boolean isMonitorSaverEnabled(Context context) {
        return prefs(context).getBoolean(KEY_MONITOR_SAVER, true);
    }

    static void setMonitorSaverEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_MONITOR_SAVER, enabled).apply();
    }

    static boolean isAutoColdEnabled(Context context) {
        return prefs(context).getBoolean(KEY_AUTO_COLD, false);
    }

    static void setAutoColdEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_AUTO_COLD, enabled).apply();
    }

    static boolean isNightModeEnabled(Context context) {
        return prefs(context).getBoolean(KEY_NIGHT_MODE, true);
    }

    static void setNightModeEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_NIGHT_MODE, enabled).apply();
    }

    private static boolean ensureBool(Context context, SharedPreferences p, String key, boolean def) {
        String gk = globalKey(key);
        if (GlobalConfig.contains(context.getContentResolver(), gk)) return true;
        return GlobalConfig.putBool(context, gk, p.getBoolean(key, def));
    }

    private static boolean ensureInt(Context context, SharedPreferences p, String key, int def) {
        String gk = globalKey(key);
        if (GlobalConfig.contains(context.getContentResolver(), gk)) return true;
        return GlobalConfig.putInt(context, gk, clampSeconds(p.getInt(key, def)));
    }

    private static boolean ensureString(Context context, SharedPreferences p, String key, String def) {
        String gk = globalKey(key);
        if (GlobalConfig.contains(context.getContentResolver(), gk)) return true;
        return GlobalConfig.putString(context, gk, p.getString(key, def));
    }
}
