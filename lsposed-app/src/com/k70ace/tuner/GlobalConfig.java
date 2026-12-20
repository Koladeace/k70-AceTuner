package com.k70ace.tuner;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;

/** Acceso a la configuracion compartida via Settings.Global (visible entre paquetes). */
final class GlobalConfig {
    static final String PREFIX = "k70_tuner_";

    static final String G_ENABLED = PREFIX + ConfigStore.KEY_ENABLED;
    static final String G_CLAMP = PREFIX + ConfigStore.KEY_CLAMP;
    static final String G_NOARG = PREFIX + ConfigStore.KEY_NOARG;
    static final String G_TIMEOUT = PREFIX + ConfigStore.KEY_TIMEOUT;
    static final String G_SKIP_ESSENTIAL = PREFIX + ConfigStore.KEY_SKIP_ESSENTIAL;
    static final String G_MAX_SEC = PREFIX + ConfigStore.KEY_MAX_SEC;
    static final String G_SCREEN_OFF_ONLY = PREFIX + ConfigStore.KEY_SCREEN_OFF_ONLY;
    static final String G_SKIP_AUXILIARY = PREFIX + ConfigStore.KEY_SKIP_AUXILIARY;
    static final String G_PROTECT_MODE = PREFIX + ConfigStore.KEY_PROTECT_MODE;
    static final String G_PROTECTED_WORDS = PREFIX + ConfigStore.KEY_PROTECTED_WORDS;
    static final String G_APP_OVERRIDES = PREFIX + ConfigStore.KEY_APP_OVERRIDES;

    static final String[] ALL_KEYS = new String[] {
            G_ENABLED, G_CLAMP, G_NOARG, G_TIMEOUT, G_SKIP_ESSENTIAL, G_MAX_SEC,
            G_SCREEN_OFF_ONLY, G_SKIP_AUXILIARY, G_PROTECT_MODE, G_PROTECTED_WORDS, G_APP_OVERRIDES
    };

    private GlobalConfig() {
    }

    static boolean contains(ContentResolver cr, String key) {
        try {
            return Settings.Global.getString(cr, key) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean getBool(ContentResolver cr, String key, boolean def) {
        try {
            return Settings.Global.getInt(cr, key, def ? 1 : 0) != 0;
        } catch (Throwable t) {
            return def;
        }
    }

    static int getInt(ContentResolver cr, String key, int def) {
        try {
            return Settings.Global.getInt(cr, key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    static String getString(ContentResolver cr, String key, String def) {
        try {
            String v = Settings.Global.getString(cr, key);
            return v == null ? def : v;
        } catch (Throwable t) {
            return def;
        }
    }

    static boolean putBool(Context ctx, String key, boolean value) {
        return putInt(ctx, key, value ? 1 : 0);
    }

    static boolean putInt(Context ctx, String key, int value) {
        try {
            return Settings.Global.putInt(ctx.getContentResolver(), key, value);
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean putString(Context ctx, String key, String value) {
        try {
            return Settings.Global.putString(ctx.getContentResolver(), key, value);
        } catch (Throwable t) {
            return false;
        }
    }
}
