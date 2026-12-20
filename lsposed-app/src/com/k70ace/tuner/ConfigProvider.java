package com.k70ace.tuner;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

public class ConfigProvider extends ContentProvider {
    static final String AUTHORITY = "com.k70ace.tuner.config";
    static final Uri URI = Uri.parse("content://" + AUTHORITY + "/config");

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (!"get_config".equals(method)) {
            return null;
        }
        Context ctx = getContext();
        if (ctx == null) {
            return null;
        }
        Bundle b = new Bundle();
        b.putBoolean(ConfigStore.KEY_ENABLED, ConfigStore.readBool(ctx, ConfigStore.KEY_ENABLED, true));
        b.putBoolean(ConfigStore.KEY_CLAMP, ConfigStore.readBool(ctx, ConfigStore.KEY_CLAMP, true));
        b.putBoolean(ConfigStore.KEY_NOARG, ConfigStore.readBool(ctx, ConfigStore.KEY_NOARG, true));
        b.putBoolean(ConfigStore.KEY_TIMEOUT, ConfigStore.readBool(ctx, ConfigStore.KEY_TIMEOUT, true));
        b.putBoolean(ConfigStore.KEY_SKIP_ESSENTIAL, ConfigStore.readBool(ctx, ConfigStore.KEY_SKIP_ESSENTIAL, true));
        b.putBoolean(ConfigStore.KEY_SCREEN_OFF_ONLY, ConfigStore.readBool(ctx, ConfigStore.KEY_SCREEN_OFF_ONLY, ConfigStore.DEFAULT_SCREEN_OFF_ONLY));
        b.putBoolean(ConfigStore.KEY_SKIP_AUXILIARY, ConfigStore.readBool(ctx, ConfigStore.KEY_SKIP_AUXILIARY, ConfigStore.DEFAULT_SKIP_AUXILIARY));
        b.putString(ConfigStore.KEY_PROTECT_MODE, ConfigStore.readString(ctx, ConfigStore.KEY_PROTECT_MODE, ConfigStore.DEFAULT_PROTECT_MODE));
        b.putString(ConfigStore.KEY_PROTECTED_WORDS, ConfigStore.readString(ctx, ConfigStore.KEY_PROTECTED_WORDS, ConfigStore.DEFAULT_PROTECTED_WORDS));
        b.putString(ConfigStore.KEY_APP_OVERRIDES, ConfigStore.readString(ctx, ConfigStore.KEY_APP_OVERRIDES, ConfigStore.DEFAULT_APP_OVERRIDES));
        b.putInt(ConfigStore.KEY_MAX_SEC, ConfigStore.clampSeconds(
                ConfigStore.readInt(ctx, ConfigStore.KEY_MAX_SEC, ConfigStore.DEFAULT_MAX_SEC)));
        return b;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) {
        return null;
    }
}
