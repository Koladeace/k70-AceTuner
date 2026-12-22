package com.k70ace.tuner;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Tile de ajustes rapidos para alternar el perfil KernelSU balanced/battery. */
public class ProfileTileService extends TileService {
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
                toggleProfile();
            }
        };
        if (isLocked()) unlockAndRun(action);
        else action.run();
    }

    private void toggleProfile() {
        final Context app = getApplicationContext();
        final KsuController.Status st = MonitorState.ksuStatus;
        final String next = (st != null && st.ok && "battery".equals(st.profile)) ? "balanced" : "battery";
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    LogFile.init(app);
                    RootShell.Result r = KsuController.applyProfile(next);
                    boolean ok = !r.timedOut && (r.code == 0 || r.output.contains("Perfil"));
                    if (ok) {
                        if (st != null) st.profile = next;
                        MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                                "Perfil KernelSU desde Tile: " + next);
                    } else {
                        MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                "Perfil KernelSU desde Tile fallo: " + (r.timedOut ? "tiempo agotado" : "sin respuesta"));
                    }
                } catch (Throwable t) {
                    MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP, "Tile perfil: " + t);
                }
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        updateTile();
                    }
                });
            }
        }, "k70-tile-profile").start();
    }

    private void updateTile() {
        try {
            Tile tile = getQsTile();
            if (tile == null) return;
            KsuController.Status st = MonitorState.ksuStatus;
            String profile = st != null && st.ok ? st.profile : "balanced";
            boolean battery = "battery".equals(profile);
            tile.setState(battery ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            tile.setLabel("K70 Perfil");
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                tile.setSubtitle("Perfil " + profile);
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
            requestListeningState(context, new ComponentName(context, ProfileTileService.class));
        } catch (Throwable ignored) {
        }
    }
}
