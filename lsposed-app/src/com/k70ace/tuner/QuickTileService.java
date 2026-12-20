package com.k70ace.tuner;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Ajuste rapido para activar/desactivar el limite de wakelocks desde la barra de notificaciones. */
public class QuickTileService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        final boolean next = !ConfigStore.readBool(this, ConfigStore.KEY_ENABLED, true);
        if (isLocked()) {
            unlockAndRun(new Runnable() {
                @Override
                public void run() {
                    toggle(next);
                }
            });
        } else {
            toggle(next);
        }
    }

    private void toggle(boolean enabled) {
        LogFile.init(this);
        ConfigStore.writeBool(this, ConfigStore.KEY_ENABLED, enabled);
        try {
            getContentResolver().notifyChange(ConfigProvider.URI, null);
        } catch (Throwable ignored) {
        }
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                enabled ? "Limite de wakelocks activado desde el Tile" : "Limite de wakelocks desactivado desde el Tile");
        updateTile();
    }

    private void updateTile() {
        try {
            Tile tile = getQsTile();
            if (tile == null) return;
            boolean enabled = ConfigStore.readBool(this, ConfigStore.KEY_ENABLED, true);
            tile.setState(enabled ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            tile.setLabel("K70 Limite");
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                tile.setSubtitle(enabled ? "Wakelocks activos" : "Desactivado");
            }
            try {
                tile.setIcon(Icon.createWithResource(this, R.drawable.ic_stat_monitor));
            } catch (Throwable ignored) {
            }
            tile.updateTile();
        } catch (Throwable ignored) {
        }
    }

    static void refresh(Context context) {
        try {
            requestListeningState(context, new ComponentName(context, QuickTileService.class));
        } catch (Throwable ignored) {
        }
    }
}
