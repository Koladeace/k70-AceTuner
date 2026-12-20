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
}
