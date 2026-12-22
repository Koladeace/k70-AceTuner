package com.k70ace.tuner;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Interfaz moderna de K70 Ace Tuner: cabecera con estado en vivo, 4 pestanas
 * (Panel, Registro, Ajustes, Updates) y monitor en tiempo real.
 */
public class MainActivity extends Activity {
    static final int REQ_EXPORT = 7101;
    static final int REQ_IMPORT = 7102;

    Ui ui;

    private FrameLayout contentHost;
    private final LinearLayout[] tabContainers = new LinearLayout[4];
    private final TextView[] tabLabels = new TextView[4];
    private final View[] tabIndicators = new View[4];
    private final String[] tabTitles = new String[] { "Panel", "Registro", "Ajustes", "Updates" };

    private RingView ring;
    private TextView chipMonitor;
    private TextView chipPerm;
    private TextView chipKsu;
    private TextView chipNet;

    private DashboardPanel dashboard;
    private LogPanel logPanel;
    private SettingsPanel settingsPanel;
    private UpdatesPanel updatesPanel;

    private int currentTab = 0;
    private boolean resumed = false;
    private boolean refreshScheduled = false;
    private boolean writeWarned = false;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService rootExecutor = Executors.newSingleThreadExecutor();

    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            scheduleRefresh();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LogFile.init(this);
        boolean syncOk = ConfigStore.migrateToGlobal(this);
        ui = new Ui(this);
        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt("k70_tab", 0);
        }
        if (currentTab < 0 || currentTab > 3) currentTab = 0;

        buildUi();
        if (ConfigStore.isMonitorEnabled(this)) {
            MonitorService.start(this);
        }
        if (!syncOk) {
            warnWrite();
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 && !Diagnostics.hasPostNotifications(this)) {
            try {
                requestPermissions(new String[] { android.Manifest.permission.POST_NOTIFICATIONS }, 7001);
            } catch (Throwable ignored) {
            }
        }
        QuickTileService.refresh(this);
        ColdTileService.refresh(this);
        ProfileTileService.refresh(this);
    }

    private void buildUi() {
        LinearLayout root = ui.column();
        root.setBackgroundColor(ui.p.bg);

        // --- Cabecera ---
        LinearLayout header = ui.column();
        header.setBackground(ui.headerGradient());
        int hp = ui.dp(16);
        header.setPadding(hp, ui.dp(14), hp, ui.dp(14));

        LinearLayout top = ui.row();
        LinearLayout titles = ui.column();
        TextView title = ui.text("K70 Ace Tuner", 21, ui.p.headerText, true);
        titles.addView(title);
        TextView subtitle = ui.text("Redmi K70 · KernelSU + LSPosed · v" + Diagnostics.appVersion(this),
                12, ui.p.headerMuted, false);
        titles.addView(subtitle);
        top.addView(titles, ui.lpWeight(1));

        ring = new RingView(this);
        LinearLayout.LayoutParams ringLp = new LinearLayout.LayoutParams(ui.dp(66), ui.dp(66));
        top.addView(ring, ringLp);
        header.addView(top, ui.lpMatchWrap());

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = ui.row();
        chips.setPadding(0, ui.dp(10), 0, 0);
        chipMonitor = ui.headerChip("Monitor: --");
        chipPerm = ui.headerChip("Permiso: --");
        chipKsu = ui.headerChip("KSU: --");
        chipNet = ui.headerChip("Red: --");
        addHeaderChip(chips, chipMonitor);
        addHeaderChip(chips, chipPerm);
        addHeaderChip(chips, chipKsu);
        addHeaderChip(chips, chipNet);
        chipScroll.addView(chips);
        header.addView(chipScroll, ui.lpMatchWrap());
        root.addView(header, ui.lpMatchWrap());

        // --- Pestanas ---
        LinearLayout tabBar = ui.row();
        tabBar.setBackgroundColor(ui.p.surface);
        tabBar.setElevation(ui.dp(2));
        tabBar.setPadding(ui.dp(6), 0, ui.dp(6), 0);
        for (int i = 0; i < tabTitles.length; i++) {
            final int idx = i;
            LinearLayout tab = ui.column();
            tab.setGravity(Gravity.CENTER_HORIZONTAL);
            tab.setPadding(0, ui.dp(10), 0, ui.dp(6));
            tab.setBackground(ui.ripple(0x00000000, 12));
            TextView label = ui.text(tabTitles[i], 12, ui.p.textMuted, true);
            tab.addView(label);
            View ind = new View(this);
            LinearLayout.LayoutParams indLp = new LinearLayout.LayoutParams(ui.dp(26), ui.dp(3));
            indLp.topMargin = ui.dp(6);
            ind.setLayoutParams(indLp);
            ind.setBackground(ui.rounded(ui.p.accentDark, 3));
            ind.setVisibility(View.INVISIBLE);
            tab.addView(ind);
            tab.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectTab(idx, null);
                }
            });
            tabBar.addView(tab, ui.lpWeight(1));
            tabContainers[i] = tab;
            tabLabels[i] = label;
            tabIndicators[i] = ind;
        }
        root.addView(tabBar, ui.lpMatchWrap());

        contentHost = new FrameLayout(this);
        contentHost.setBackgroundColor(ui.p.bg);
        root.addView(contentHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);

        // --- Paneles ---
        dashboard = new DashboardPanel(this);
        logPanel = new LogPanel(this);
        settingsPanel = new SettingsPanel(this);
        updatesPanel = new UpdatesPanel(this);
        selectTab(currentTab, null);
    }

    private void addHeaderChip(LinearLayout chips, TextView chip) {
        LinearLayout.LayoutParams lp = ui.lpWrapWrap();
        lp.rightMargin = ui.dp(6);
        chips.addView(chip, lp);
    }

    void selectTab(int index, String logFilter) {
        if (index < 0 || index > 3) return;
        if (index == 1 && logFilter != null) {
            logPanel.setFilter(logFilter);
        }
        currentTab = index;
        View v;
        if (index == 0) v = dashboard.view();
        else if (index == 1) v = logPanel.view();
        else if (index == 2) v = settingsPanel.view();
        else v = updatesPanel.view();
        contentHost.removeAllViews();
        contentHost.addView(v, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        for (int i = 0; i < tabContainers.length; i++) {
            boolean on = i == index;
            tabLabels[i].setTextColor(on ? ui.p.accentDark : ui.p.textMuted);
            tabIndicators[i].setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        }
        if (index == 0) dashboard.refresh();
        else if (index == 1) logPanel.refresh();
        else if (index == 2) settingsPanel.onShown();
        else updatesPanel.onShown();
        scheduleRefresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        MonitorState.registerListener(refreshRunnable);
        if (ConfigStore.isMonitorEnabled(this) && !MonitorState.serviceRunning) {
            MonitorService.start(this);
        }
        if (updatesPanel != null) {
            if (currentTab == 2) settingsPanel.onShown();
            updatesPanel.onShown();
        }
        scheduleRefresh();
        refreshUiNow();
    }

    @Override
    protected void onPause() {
        resumed = false;
        MonitorState.unregisterListener(refreshRunnable);
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("k70_tab", currentTab);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (requestCode == REQ_EXPORT) {
            rootExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        BackupManager.writeExport(MainActivity.this, uri);
                        MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                                "Copia exportada: configuracion y registro");
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(MainActivity.this, "Copia exportada correctamente", Toast.LENGTH_LONG).show();
                            }
                        });
                    } catch (final Throwable t) {
                        MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                "Exportar copia fallo: " + shortError(t));
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(MainActivity.this, "No se pudo exportar: " + shortError(t), Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                }
            });
        } else if (requestCode == REQ_IMPORT) {
            rootExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        final String summary = BackupManager.importFromUri(MainActivity.this, uri);
                        LearningEngine.invalidate();
                        if (KsuController.hasWriteSecureSettings(MainActivity.this)) {
                            ConfigStore.syncLocalToGlobal(MainActivity.this);
                        }
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (ConfigStore.isMonitorEnabled(MainActivity.this)) MonitorService.start(MainActivity.this);
                                else MonitorService.stop(MainActivity.this);
                                notifyProvider();
                                if (settingsPanel != null) settingsPanel.onShown();
                                refreshAfterSettingChange();
                                Toast.makeText(MainActivity.this, summary, Toast.LENGTH_LONG).show();
                            }
                        });
                    } catch (final Throwable t) {
                        MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                "Importar copia fallo: " + shortError(t));
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(MainActivity.this, "No se pudo importar: " + shortError(t), Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                }
            });
        }
    }

    @Override
    protected void onDestroy() {
        MonitorState.unregisterListener(refreshRunnable);
        uiHandler.removeCallbacksAndMessages(null);
        rootExecutor.shutdownNow();
        if (updatesPanel != null) updatesPanel.shutdown();
        super.onDestroy();
    }

    private void scheduleRefresh() {
        if (refreshScheduled || !resumed) return;
        refreshScheduled = true;
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                refreshScheduled = false;
                if (resumed) refreshUiNow();
            }
        }, 140L);
    }

    private void refreshUiNow() {
        refreshHeader();
        if (currentTab == 0 && dashboard != null) dashboard.refresh();
        else if (currentTab == 1 && logPanel != null) logPanel.refresh();
        else if (currentTab == 2 && settingsPanel != null) settingsPanel.refresh();
    }

    private void refreshHeader() {
        if (ring == null) return;
        MonitorState.Sample s = MonitorState.latestSample();
        if (s != null) {
            int color = s.batteryPct <= 15f ? ui.p.red
                    : (s.batteryPct <= 30f ? ui.p.orange : ui.p.accent);
            ring.setData(s.batteryPct, s.charging ? "cargando" : "bateria", color);
        } else {
            ring.setData(0f, "esperando", ui.p.accent);
        }

        boolean running = MonitorState.serviceRunning;
        setChip(chipMonitor, running ? "Monitor activo" : "Monitor detenido",
                running ? 0x3310B981 : 0x33EF4444, ui.p.headerChipText);

        boolean perm = KsuController.hasWriteSecureSettings(this);
        setChip(chipPerm, perm ? "Permiso OK" : "Permiso falta",
                perm ? 0x3310B981 : 0x44F59E0B, ui.p.headerChipText);

        KsuController.Status st = MonitorState.ksuStatus;
        if (st != null && st.ok) {
            setChip(chipKsu, "KSU: " + st.profile, 0x3310B981, ui.p.headerChipText);
        } else {
            setChip(chipKsu, "KSU: --", 0x33FFFFFF, ui.p.headerChipText);
        }

        if (s != null) {
            String net = s.netType + " · " + (s.screenOn ? "pantalla on" : "pantalla off");
            setChip(chipNet, "Red: " + net, 0x33FFFFFF, ui.p.headerChipText);
        } else {
            setChip(chipNet, "Red: --", 0x33FFFFFF, ui.p.headerChipText);
        }
    }

    private void setChip(TextView chip, String text, int bg, int fg) {
        if (chip == null) return;
        if (!text.equals(chip.getText().toString())) chip.setText(text);
        chip.setBackground(ui.rounded(bg, 20));
        chip.setTextColor(fg);
    }

    // ------------------------------------------------------------------
    // Acciones invocadas por los paneles
    // ------------------------------------------------------------------

    void notifyProvider() {
        try {
            getContentResolver().notifyChange(ConfigProvider.URI, null);
        } catch (Throwable ignored) {
        }
    }

    void warnWrite() {
        if (writeWarned) return;
        writeWarned = true;
        Toast.makeText(this,
                "No se pudo escribir la configuracion del sistema (falta WRITE_SECURE_SETTINGS). Pulsa \"Conceder permiso con Root\".",
                Toast.LENGTH_LONG).show();
        MonitorState.addLog(MonitorState.LEVEL_WARN, MonitorState.SRC_APP,
                "Falta WRITE_SECURE_SETTINGS: los cambios quedan solo en la app hasta conceder el permiso");
    }

    void saveBoolSetting(String key, boolean value, String label) {
        boolean ok = ConfigStore.writeBool(this, key, value);
        if (!ok) warnWrite();
        notifyProvider();
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                label + ": " + (value ? "ON" : "OFF"));
        refreshAfterSettingChange();
    }

    void saveIntSetting(String key, int value, String label) {
        boolean ok = ConfigStore.writeInt(this, key, value);
        if (!ok) warnWrite();
        notifyProvider();
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP, label);
        refreshAfterSettingChange();
    }

    boolean saveStringSetting(String key, String value, String label) {
        boolean ok = ConfigStore.writeString(this, key, value);
        if (!ok) warnWrite();
        notifyProvider();
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP, label);
        refreshAfterSettingChange();
        return ok;
    }

    void refreshAfterSettingChange() {
        notifyProvider();
        if (dashboard != null) dashboard.refresh();
        if (currentTab == 2 && settingsPanel != null) settingsPanel.refresh();
        scheduleRefresh();
    }

    void setWakelockEnabledFromUi(boolean enabled) {
        saveBoolSetting(ConfigStore.KEY_ENABLED, enabled,
                enabled ? "Limite de wakelocks activado" : "Limite de wakelocks desactivado");
        QuickTileService.refresh(this);
    }

    void applyPreset(int sec, String name) {
        int clamped = ConfigStore.clampSeconds(sec);
        boolean ok = ConfigStore.writeInt(this, ConfigStore.KEY_MAX_SEC, clamped);
        ok &= ConfigStore.writeBool(this, ConfigStore.KEY_CLAMP, true);
        ok &= ConfigStore.writeBool(this, ConfigStore.KEY_NOARG, true);
        ok &= ConfigStore.writeBool(this, ConfigStore.KEY_TIMEOUT, true);
        ok &= ConfigStore.writeBool(this, ConfigStore.KEY_SKIP_ESSENTIAL, true);
        if (!ok) warnWrite();
        notifyProvider();
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                "Preset aplicado: " + name + " (" + clamped + " s)");
        refreshAfterSettingChange();
        Toast.makeText(this, "Preset " + name + ": maximo " + clamped + " s", Toast.LENGTH_SHORT).show();
    }

    void resetDefaults() {
        boolean ok = ConfigStore.resetDefaults(this);
        if (!ok) warnWrite();
        notifyProvider();
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                "Ajustes de wakelocks restablecidos a valores por defecto");
        refreshAfterSettingChange();
        Toast.makeText(this, "Valores por defecto restablecidos", Toast.LENGTH_SHORT).show();
        QuickTileService.refresh(this);
    }

    void setMonitorEnabled(boolean enabled) {
        ConfigStore.setMonitorEnabled(this, enabled);
        if (enabled) {
            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP, "Monitor activado desde Ajustes");
            MonitorService.start(this);
        } else {
            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP, "Monitor desactivado desde Ajustes");
            MonitorService.stop(this);
        }
        scheduleRefresh();
        if (currentTab == 2) settingsPanel.refresh();
    }

    void grantPermissionWithRoot() {
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final RootShell.Result r = KsuController.grantWriteSecureSettings(MainActivity.this);
                final boolean ok = KsuController.hasWriteSecureSettings(MainActivity.this);
                if (ok) {
                    ConfigStore.syncLocalToGlobal(MainActivity.this);
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (ok) {
                            writeWarned = false;
                            MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                                    "WRITE_SECURE_SETTINGS concedido con Root y configuracion sincronizada");
                            Toast.makeText(MainActivity.this, "Permiso concedido", Toast.LENGTH_SHORT).show();
                        } else {
                            String detail = r.timedOut ? "tiempo de espera agotado" : firstLine(r.output);
                            if (detail.isEmpty()) detail = "codigo " + r.code;
                            MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                    "No se pudo conceder WRITE_SECURE_SETTINGS: " + detail);
                            Toast.makeText(MainActivity.this,
                                    "No se pudo conceder el permiso: " + detail, Toast.LENGTH_LONG).show();
                        }
                        notifyProvider();
                        refreshAfterSettingChange();
                    }
                });
            }
        });
    }

    void refreshKsuAsync() {
        if (rootExecutor.isShutdown()) return;
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final KsuController.Status st = KsuController.fetchStatus();
                MonitorState.ksuStatus = st;
                if (st.ok) {
                    if (!st.moduleVersion.isEmpty()) MonitorState.moduleVersion = st.moduleVersion;
                    if (st.moduleVersionCode != 0) MonitorState.moduleVersionCode = st.moduleVersionCode;
                    if (!st.updateJson.isEmpty()) MonitorState.moduleUpdateJson = st.updateJson;
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (st.ok) {
                            MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_KSU,
                                    "Estado KernelSU actualizado: perfil " + st.profile);
                        } else {
                            MonitorState.addLog(MonitorState.LEVEL_WARN, MonitorState.SRC_KSU,
                                    "Sin estado KernelSU: " + (st.error.isEmpty() ? "sin respuesta" : st.error));
                        }
                        ColdTileService.refresh(MainActivity.this);
                        ProfileTileService.refresh(MainActivity.this);
                        refreshAfterSettingChange();
                    }
                });
            }
        });
    }

    void applyKsuProfile(final String profile) {
        final String p = "battery".equals(profile) ? "battery" : "balanced";
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                        "Aplicando perfil KernelSU: " + p + "...");
                final RootShell.Result r = KsuController.applyProfile(p);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (r.timedOut) {
                            MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                    "Perfil " + p + ": tiempo de espera agotado con Root");
                            Toast.makeText(MainActivity.this, "Root no respondio a tiempo", Toast.LENGTH_LONG).show();
                        } else if (r.code != 0 && !r.output.contains("Perfil")) {
                            String detail = firstLine(r.output);
                            MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                    "Perfil " + p + " fallo: " + (detail.isEmpty() ? "codigo " + r.code : detail));
                            Toast.makeText(MainActivity.this,
                                    "No se pudo aplicar el perfil: " + (detail.isEmpty() ? "codigo " + r.code : detail),
                                    Toast.LENGTH_LONG).show();
                        } else {
                            MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                                    "Perfil KernelSU aplicado: " + p);
                            Toast.makeText(MainActivity.this,
                                    "Perfil " + p + " aplicado", Toast.LENGTH_SHORT).show();
                            if (KsuController.hasWriteSecureSettings(MainActivity.this)) {
                                ConfigStore.syncLocalToGlobal(MainActivity.this);
                            }
                        }
                        refreshKsuAsync();
                    }
                });
            }
        });
    }

    void applyColdMode(final boolean enabled) {
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                        enabled ? "Activando modo frio (60 Hz)..." : "Desactivando modo frio...");
                final RootShell.Result r = KsuController.applyColdMode(enabled);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (r.timedOut) {
                            MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                    "Modo frio: tiempo de espera agotado con Root");
                            Toast.makeText(MainActivity.this, "Root no respondio a tiempo", Toast.LENGTH_LONG).show();
                        } else if (r.code != 0 && !r.output.contains("Modo frio")) {
                            String detail = firstLine(r.output);
                            MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                    "Modo frio fallo: " + (detail.isEmpty() ? "codigo " + r.code : detail));
                            Toast.makeText(MainActivity.this,
                                    "No se pudo cambiar el modo frio. Actualiza el modulo KernelSU si sigue fallando.",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                                    enabled
                                            ? "Modo frio activado: refresco maximo 60 Hz (AOD sin cambios)"
                                            : "Modo frio desactivado: refresco original restaurado");
                            Toast.makeText(MainActivity.this,
                                    enabled ? "Modo frio activado (60 Hz, AOD sin cambios)"
                                            : "Modo frio desactivado: refresco original restaurado",
                                    Toast.LENGTH_SHORT).show();
                        }
                        refreshKsuAsync();
                    }
                });
            }
        });
    }

    void restoreKsu() {
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                        "Restaurando ajustes originales de KernelSU...");
                final RootShell.Result r = KsuController.restore();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (r.timedOut) {
                            MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                    "Restaurar: tiempo de espera agotado con Root");
                            Toast.makeText(MainActivity.this, "Root no respondio a tiempo", Toast.LENGTH_LONG).show();
                        } else if (r.code != 0 && !r.output.contains("restaurado")) {
                            String detail = firstLine(r.output);
                            MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                    "Restaurar fallo: " + (detail.isEmpty() ? "codigo " + r.code : detail));
                            Toast.makeText(MainActivity.this,
                                    "No se pudo restaurar: " + (detail.isEmpty() ? "codigo " + r.code : detail),
                                    Toast.LENGTH_LONG).show();
                        } else {
                            MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                                    "Ajustes originales restaurados (reinicia para aplicar qdisc/sysctl al 100%)");
                            Toast.makeText(MainActivity.this,
                                    "Estado original restaurado. Reinicia para aplicar qdisc/sysctl al 100%.",
                                    Toast.LENGTH_LONG).show();
                        }
                        refreshKsuAsync();
                    }
                });
            }
        });
    }

    void forceApplyNow() {
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                ConfigStore.syncLocalToGlobal(MainActivity.this);
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                        "Aplicar ahora: reiniciando apps del alcance de LSPosed...");
                final List<String> stopped = KsuController.forceStopScopeApps(MainActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (stopped.isEmpty()) {
                            MonitorState.addLog(MonitorState.LEVEL_WARN, MonitorState.SRC_APP,
                                    "Aplicar ahora: no se pudo reiniciar ninguna app (revisa Root y que las apps esten instaladas)");
                            Toast.makeText(MainActivity.this,
                                    "No se pudo reiniciar ninguna app. Revisa Root/KernelSU.", Toast.LENGTH_LONG).show();
                        } else {
                            StringBuilder names = new StringBuilder();
                            for (int i = 0; i < stopped.size() && i < 6; i++) {
                                if (i > 0) names.append(", ");
                                names.append(shortPkg(stopped.get(i)));
                            }
                            if (stopped.size() > 6) names.append("...");
                            MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                                    "Aplicar ahora: " + stopped.size() + " app(s) reiniciada(s): " + names);
                            Toast.makeText(MainActivity.this,
                                    "Configuracion aplicada: " + stopped.size() + " app(s) reiniciada(s)",
                                    Toast.LENGTH_LONG).show();
                        }
                        notifyProvider();
                        refreshAfterSettingChange();
                    }
                });
            }
        });
    }

    // ------------------------------------------------------------------
    // Nuevas acciones: salud/auditor, auto-frio, noche, red, alcance, copias
    // ------------------------------------------------------------------

    void setAutoColdEnabled(boolean enabled) {
        ConfigStore.setAutoColdEnabled(this, enabled);
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                enabled ? "Modo frio automatico activado (solo actuara si conviene)"
                        : "Modo frio automatico desactivado");
        if (!enabled) {
            if (!rootExecutor.isShutdown()) {
                rootExecutor.execute(new Runnable() {
                    @Override
                    public void run() {
                        RootShell.Result r = KsuController.applyColdAuto(false);
                        if (r.timedOut || (r.code != 0 && !r.output.contains("Modo frio"))) {
                            MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                    "Modo frio automatico: no se pudo desactivar en el modulo");
                        }
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                refreshKsuAsync();
                            }
                        });
                    }
                });
            }
        } else {
            if (!ForegroundApp.hasUsageAccess(this) && !rootExecutor.isShutdown()) {
                rootExecutor.execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            KsuController.grantUsageStats(MainActivity.this);
                            boolean ok = ForegroundApp.hasUsageAccess(MainActivity.this);
                            MonitorState.addLog(ok ? MonitorState.LEVEL_OK : MonitorState.LEVEL_WARN,
                                    MonitorState.SRC_APP,
                                    ok ? "Acceso de uso concedido (deteccion de juegos en primer plano sin Root por tick)"
                                            : "Sin acceso de uso; la deteccion de juegos usara Root cada ~20 s");
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
            Toast.makeText(this,
                    "Modo frio automatico activado: solo actuara con bateria <30 %, temperatura >42 C o de noche con pantalla apagada; se apaga al cargar o con un juego en primer plano.",
                    Toast.LENGTH_LONG).show();
        }
        refreshAfterSettingChange();
        ColdTileService.refresh(this);
    }

    void setNightModeEnabled(boolean enabled) {
        ConfigStore.setNightModeEnabled(this, enabled);
        LearningEngine.invalidate();
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                enabled ? "Modo noche del monitor activado" : "Modo noche del monitor desactivado");
        refreshAfterSettingChange();
    }

    void saveNightWindow(int start, int end) {
        if (start < 0 || start > 23 || end < 0 || end > 23 || start == end) {
            Toast.makeText(this, "Franja invalida: usa horas 0-23 y distinto inicio/fin", Toast.LENGTH_SHORT).show();
            return;
        }
        ConfigStore.prefs(this).edit()
                .putInt(ConfigStore.KEY_NIGHT_START, start)
                .putInt(ConfigStore.KEY_NIGHT_END, end).apply();
        LearningEngine.invalidate();
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                String.format(Locale.US, "Ventana nocturna manual: %02d:00-%02d:00", start, end));
        refreshAfterSettingChange();
    }

    void resetNightWindow() {
        ConfigStore.prefs(this).edit()
                .remove(ConfigStore.KEY_NIGHT_START)
                .remove(ConfigStore.KEY_NIGHT_END).apply();
        LearningEngine.invalidate();
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                "Ventana nocturna: automatica (aprendida o 23:00-07:00)");
        refreshAfterSettingChange();
    }

    void runBatteryAudit() {
        if (rootExecutor.isShutdown()) return;
        Toast.makeText(this, "Ejecutando auditor de consumo con Root...", Toast.LENGTH_SHORT).show();
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final String text = BatteryAuditor.audit();
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                        "Auditor de consumo ejecutado bajo demanda");
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        showTextDialog("Auditor de consumo", text, "Consumo");
                    }
                });
            }
        });
    }

    void showOriginalSettings() {
        if (rootExecutor.isShutdown()) return;
        Toast.makeText(this, "Leyendo ajustes originales con Root...", Toast.LENGTH_SHORT).show();
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                RootShell.Result r = KsuController.fetchOriginal();
                final String text;
                if (r.timedOut) text = "Tiempo de espera agotado al leer los ajustes originales.";
                else if (r.output.trim().isEmpty()) text = "Sin respuesta de k70ctl orig.";
                else text = r.output.trim();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        showTextDialog("Ajustes originales", text, "Ajustes originales");
                    }
                });
            }
        });
    }

    void networkDiagnose() {
        if (rootExecutor.isShutdown()) return;
        Toast.makeText(this, "Ejecutando diagnostico de red con Root...", Toast.LENGTH_SHORT).show();
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                RootShell.Result r = KsuController.networkDiag();
                final String text;
                if (r.timedOut) text = "Tiempo de espera agotado en el diagnostico de red.";
                else if (r.output.trim().isEmpty()) text = "Sin respuesta de k70ctl netdiag.";
                else text = r.output.trim();
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                        "Diagnostico de red ejecutado bajo demanda");
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        showTextDialog("Diagnostico de red", text, "Diagnostico de red");
                    }
                });
            }
        });
    }

    void networkRepair() {
        if (rootExecutor.isShutdown()) return;
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                        "Reparando red (reaplicando sysctl, qdisc y ajustes)...");
                final RootShell.Result r = KsuController.networkRepair();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        boolean ok = !r.timedOut && r.code == 0;
                        if (ok) {
                            MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                                    "Red reaplicada sin tocar WiFi 5 GHz, SIM 2, AOD ni refresco");
                            Toast.makeText(MainActivity.this,
                                    "Red reaplicada (sin tocar 5 GHz, SIM 2, AOD ni refresco)",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            String detail = firstLine(r.output);
                            MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                    "Reparar red fallo: " + (r.timedOut ? "tiempo agotado" : (detail.isEmpty() ? "codigo " + r.code : detail)));
                            Toast.makeText(MainActivity.this,
                                    "No se pudo reparar la red: " + (r.timedOut ? "tiempo agotado" : detail),
                                    Toast.LENGTH_LONG).show();
                        }
                        refreshKsuAsync();
                    }
                });
            }
        });
    }

    void loadScopeAsync(final boolean showToast) {
        if (rootExecutor.isShutdown()) return;
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final LspScope.Result res = LspScope.list(MainActivity.this);
                applyScopeResult(res);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (settingsPanel != null) settingsPanel.refreshScope();
                        if (showToast && !res.ok) {
                            Toast.makeText(MainActivity.this,
                                    "No se pudo leer el alcance: " + safeError(res.error), Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        });
    }

    void addScopePackage(final String pkg) {
        if (!LspScope.validPkg(pkg)) {
            Toast.makeText(this, "Paquete invalido", Toast.LENGTH_SHORT).show();
            return;
        }
        if (rootExecutor.isShutdown()) return;
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final LspScope.Result res = LspScope.add(MainActivity.this, pkg);
                MonitorState.lspScopeAt = System.currentTimeMillis();
                if (res.ok) {
                    applyScopeResult(res);
                    MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                            "Alcance LSPosed: anadida " + pkg + " (requiere reinicio)");
                } else {
                    MonitorState.lspScopeError = res.error == null ? "error" : res.error;
                    MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                            "Alcance LSPosed: fallo al anadir " + pkg + ": " + safeError(res.error));
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (settingsPanel != null) settingsPanel.refreshScope();
                        if (res.ok) {
                            showRebootNotice("App anadida al alcance: " + pkg
                                    + "\n(Si ya estaba presente, no se duplico.)");
                        } else {
                            Toast.makeText(MainActivity.this,
                                    "No se pudo anadir al alcance: " + safeError(res.error), Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        });
    }

    void removeScopePackage(final String pkg) {
        if (!LspScope.validPkg(pkg)) {
            Toast.makeText(this, "Paquete invalido", Toast.LENGTH_SHORT).show();
            return;
        }
        if (rootExecutor.isShutdown()) return;
        rootExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final LspScope.Result res = LspScope.remove(MainActivity.this, pkg);
                MonitorState.lspScopeAt = System.currentTimeMillis();
                if (res.ok) {
                    applyScopeResult(res);
                    MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                            "Alcance LSPosed: quitada " + pkg + " (requiere reinicio)");
                } else {
                    MonitorState.lspScopeError = res.error == null ? "error" : res.error;
                    MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                            "Alcance LSPosed: fallo al quitar " + pkg + ": " + safeError(res.error));
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (settingsPanel != null) settingsPanel.refreshScope();
                        if (res.ok) {
                            showRebootNotice("App quitada del alcance: " + pkg);
                        } else {
                            Toast.makeText(MainActivity.this,
                                    "No se pudo quitar del alcance: " + safeError(res.error), Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        });
    }

    private void applyScopeResult(LspScope.Result res) {
        MonitorState.lspScopeAt = System.currentTimeMillis();
        if (res != null && res.ok) {
            MonitorState.lspScopePackages = res.packages;
            MonitorState.lspScopeError = "";
        } else {
            MonitorState.lspScopeError = res == null || res.error == null ? "sin respuesta" : res.error;
            if (res != null && res.packages != null && !res.packages.isEmpty()) {
                MonitorState.lspScopePackages = res.packages;
            } else {
                MonitorState.lspScopePackages = null;
            }
        }
    }

    private void showRebootNotice(String detail) {
        new AlertDialog.Builder(this)
                .setTitle("Reinicio requerido")
                .setMessage(detail + "\n\nLSPosed mantiene el alcance en cache en memoria, por lo que el cambio se aplica tras reiniciar el sistema.\n\nNo se reinicio el proceso lspd para evitar romper la conexion con el system server.")
                .setPositiveButton("Entendido", null)
                .show();
    }

    void exportBackup() {
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, BackupManager.suggestedName());
            startActivityForResult(i, REQ_EXPORT);
        } catch (Throwable t) {
            Toast.makeText(this, "No se pudo abrir el selector de archivos: " + shortError(t), Toast.LENGTH_LONG).show();
        }
    }

    void importBackup() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT);
        } catch (Throwable t) {
            Toast.makeText(this, "No se pudo abrir el selector de archivos: " + shortError(t), Toast.LENGTH_LONG).show();
        }
    }

    void showTextDialog(final String title, final String text, final String copyLabel) {
        TextView tv = ui.text(text == null ? "" : text, 11, ui.p.text, false);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setPadding(ui.dp(18), ui.dp(8), ui.dp(18), ui.dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(sv)
                .setPositiveButton("Copiar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Intents.copyToClipboard(MainActivity.this, copyLabel, text == null ? "" : text);
                    }
                })
                .setNegativeButton("Cerrar", null)
                .show();
    }

    private static String shortError(Throwable t) {
        if (t == null) return "error";
        String m = t.getMessage();
        if (m == null || m.trim().isEmpty()) return t.getClass().getSimpleName();
        m = m.replace('\n', ' ').trim();
        return m.length() > 140 ? m.substring(0, 140) : m;
    }

    private static String safeError(String err) {
        if (err == null || err.trim().isEmpty()) return "sin respuesta";
        return err.length() > 160 ? err.substring(0, 160) : err;
    }

    private static String shortPkg(String pkg) {
        if (pkg == null) return "?";
        int dot = pkg.lastIndexOf('.');
        return dot >= 0 && pkg.length() - dot > 1 ? pkg.substring(dot + 1) : pkg;
    }

    private static String firstLine(String text) {
        if (text == null) return "";
        for (String line : text.split("\n")) {
            String s = line.trim();
            if (!s.isEmpty()) return s.length() > 160 ? s.substring(0, 160) : s;
        }
        return "";
    }
}
