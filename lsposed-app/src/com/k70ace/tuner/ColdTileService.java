package com.k70ace.tuner;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Tile de ajustes rapidos para activar/desactivar el modo frio manual (60 Hz). */
public class ColdTileService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        Runnable action = new Runnable() {
            @Override
            public void run() {
                toggleManual();
            }
        };
        if (isLocked()) unlockAndRun(action);
        else action.run();
    }

    private void toggleManual() {
        final Context app = getApplicationContext();
        final KsuController.Status st = MonitorState.ksuStatus;
        final boolean next = !(st != null && st.ok && st.coldManual);
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    LogFile.init(app);
                    RootShell.Result r = KsuController.applyColdMode(next);
                    boolean ok = !r.timedOut && (r.code == 0 || r.output.contains("Modo frio"));
                    if (ok) {
                        if (st != null) {
                            st.coldManual = next;
                            st.coldMode = st.coldManual || st.coldAuto;
                        }
                        MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                                next ? "Modo frio manual activado desde Tile" : "Modo frio manual desactivado desde Tile");
                    } else {
                        MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                "Modo frio manual desde Tile fallo: " + (r.timedOut ? "tiempo agotado" : "sin respuesta"));
                    }
                } catch (Throwable t) {
                    MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP, "Tile modo frio: " + t);
                }
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        updateTile();
                    }
                });
            }
        }, "k70-tile-cold").start();
    }

    private void updateTile() {
        try {
            Tile tile = getQsTile();
            if (tile == null) return;
            KsuController.Status st = MonitorState.ksuStatus;
            boolean manual = st != null && st.ok && st.coldManual;
            boolean auto = st != null && st.ok && st.coldAuto;
            boolean effective = st != null && st.ok && st.coldMode;
            tile.setState(effective ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            tile.setLabel("K70 Frío");
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                tile.setSubtitle((manual ? "Manual ON" : "Manual OFF") + " · auto " + (auto ? "ON" : "OFF"));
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
            requestListeningState(context, new ComponentName(context, ColdTileService.class));
        } catch (Throwable ignored) {
        }
    }
}
