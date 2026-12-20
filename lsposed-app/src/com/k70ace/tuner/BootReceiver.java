package com.k70ace.tuner;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Inicia el monitor tras reiniciar el telefono o actualizar la app. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String action = intent.getAction();
        LogFile.init(context);
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            try {
                UpdateManager.cleanupOldDownloads(context, 0L);
                ConfigStore.migrateToGlobal(context);
            } catch (Throwable ignored) {
            }
            MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                    "App actualizada a v" + Diagnostics.appVersion(context));
            if (ConfigStore.isMonitorEnabled(context)) {
                MonitorService.start(context);
            }
            return;
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)) {
            if (ConfigStore.isMonitorEnabled(context)) {
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_MONITOR,
                        "Arranque del sistema: iniciando monitor en tiempo real");
                MonitorService.start(context);
            }
        }
    }
}
