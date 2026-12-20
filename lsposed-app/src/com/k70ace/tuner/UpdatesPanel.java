package com.k70ace.tuner;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Pestana Actualizaciones: GitHub Releases, verificacion SHA-256/firma y auto-check. */
final class UpdatesPanel {
    private static final long AUTO_CHECK_MIN_INTERVAL_MS = 5L * 60L * 1000L;
    private static final long CACHE_MAX_AGE_MS = 7L * 24L * 3600L * 1000L;

    private final MainActivity act;
    private final Ui ui;
    private final ScrollView scroll;
    private final LinearLayout content;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final TextView tvInstalled;
    private final TextView tvStatus;
    private final TextView tvLastCheck;
    private final ProgressBar progress;
    private final Button btnCheck;
    private final Button btnCancel;
    private final Switch swAuto;
    private final TextView tvReleaseTitle;
    private final TextView tvReleaseMeta;
    private final TextView tvReleaseNotes;
    private final Button btnInstallRoot;
    private final Button btnInstallNormal;
    private final Button btnViewNotes;

    private final AtomicBoolean cancelDownload = new AtomicBoolean(false);
    private volatile boolean downloading = false;
    private boolean autoCheckedThisOpen = false;
    private UpdateManager.ReleaseInfo lastRelease = null;
    private boolean updatingAuto = false;

    UpdatesPanel(MainActivity act) {
        this.act = act;
        this.ui = act.ui;
        this.scroll = new ScrollView(act);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(ui.p.bg);
        this.content = ui.column();
        int pad = ui.dp(16);
        content.setPadding(pad, ui.dp(12), pad, ui.dp(28));
        scroll.addView(content);

        // --- Estado ---
        LinearLayout card = ui.card(content, "Actualizaciones (GitHub Releases)",
                "El APK se descarga desde el ultimo release, se comprueba su SHA-256, la firma y la version antes de instalar. Repositorio: "
                        + UpdateManager.UPDATE_GITHUB_REPO);
        tvInstalled = ui.text("Version instalada: v" + Diagnostics.appVersion(act)
                + " (" + Diagnostics.appVersionCode(act) + ")", 14, ui.p.text, true);
        card.addView(tvInstalled);

        tvLastCheck = ui.text("Ultima comprobacion: --", 12, ui.p.textMuted, false);
        tvLastCheck.setPadding(0, ui.dp(2), 0, ui.dp(8));
        card.addView(tvLastCheck);

        swAuto = new Switch(act);
        swAuto.setText("Comprobar al abrir la app");
        swAuto.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        swAuto.setTextColor(ui.p.text);
        swAuto.setChecked(ConfigStore.prefs(act).getBoolean(ConfigStore.KEY_AUTO_CHECK_UPDATES, true));
        swAuto.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingAuto) return;
            ConfigStore.prefs(act).edit().putBoolean(ConfigStore.KEY_AUTO_CHECK_UPDATES, isChecked).apply();
        });
        card.addView(swAuto);

        progress = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.p.accentDark));
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams pLp = ui.lpMatchWrap();
        pLp.topMargin = ui.dp(8);
        pLp.bottomMargin = ui.dp(4);
        card.addView(progress, pLp);

        tvStatus = ui.text("Pulsa \"Buscar actualizacion\" para consultar GitHub.", 12, ui.p.textMuted, false);
        tvStatus.setLineSpacing(ui.dp(2), 1.0f);
        tvStatus.setPadding(0, ui.dp(4), 0, ui.dp(10));
        card.addView(tvStatus);

        LinearLayout row = ui.row();
        btnCheck = ui.button("Buscar actualizacion", Ui.STYLE_PRIMARY);
        btnCheck.setOnClickListener(v -> checkForUpdates(true));
        row.addView(btnCheck, ui.lpWeight(1));
        View sp = new View(act);
        sp.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(8), 1));
        row.addView(sp);
        btnCancel = ui.button("Cancelar", Ui.STYLE_DANGER);
        btnCancel.setVisibility(View.GONE);
        btnCancel.setOnClickListener(v -> cancelDownload());
        row.addView(btnCancel);
        card.addView(row, ui.lpMatchWrap());

        Button btnClean = ui.button("Limpiar descargas antiguas", Ui.STYLE_GHOST);
        btnClean.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnClean.setOnClickListener(v -> {
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    UpdateManager.cleanupOldDownloads(act, 0L);
                    act.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(act, "Cache de actualizaciones limpiada", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            });
        });
        LinearLayout.LayoutParams cleanLp = ui.lpMatchWrap();
        cleanLp.topMargin = ui.dp(4);
        card.addView(btnClean, cleanLp);

        // --- Ultima release ---
        LinearLayout rel = ui.card(content, "Ultima release consultada",
                "Detalles de la version mas reciente publicada en GitHub.");
        tvReleaseTitle = ui.text("Sin consultar todavia", 15, ui.p.text, true);
        rel.addView(tvReleaseTitle);
        tvReleaseMeta = ui.text("", 12, ui.p.textMuted, false);
        tvReleaseMeta.setPadding(0, ui.dp(2), 0, ui.dp(6));
        rel.addView(tvReleaseMeta);
        tvReleaseNotes = ui.text("", 12, ui.p.text, false);
        tvReleaseNotes.setLineSpacing(ui.dp(3), 1.0f);
        rel.addView(tvReleaseNotes);

        LinearLayout relRow = ui.row();
        btnInstallRoot = ui.button("Instalar con Root (KSU)", Ui.STYLE_PRIMARY);
        btnInstallRoot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnInstallRoot.setVisibility(View.GONE);
        btnInstallRoot.setOnClickListener(v -> {
            if (lastRelease != null) downloadAndInstall(lastRelease, true);
        });
        relRow.addView(btnInstallRoot, ui.lpWeight(1));
        View sp2 = new View(act);
        sp2.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(8), 1));
        relRow.addView(sp2);
        btnInstallNormal = ui.button("Instalador normal", Ui.STYLE_SECONDARY);
        btnInstallNormal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnInstallNormal.setVisibility(View.GONE);
        btnInstallNormal.setOnClickListener(v -> {
            if (lastRelease != null) downloadAndInstall(lastRelease, false);
        });
        relRow.addView(btnInstallNormal, ui.lpWeight(1));
        LinearLayout.LayoutParams relRowLp = ui.lpMatchWrap();
        relRowLp.topMargin = ui.dp(10);
        rel.addView(relRow, relRowLp);

        btnViewNotes = ui.button("Ver novedades e instalar", Ui.STYLE_SECONDARY);
        btnViewNotes.setVisibility(View.GONE);
        btnViewNotes.setOnClickListener(v -> {
            if (lastRelease != null) showUpdateDialog(lastRelease);
        });
        LinearLayout.LayoutParams notesLp = ui.lpMatchWrap();
        notesLp.topMargin = ui.dp(8);
        rel.addView(btnViewNotes, notesLp);

        // --- Notas ---
        LinearLayout help = ui.card(content, "Notas del actualizador",
                "El APK debe estar firmado con la misma clave que la app instalada; si la firma no coincide se rechaza. "
                        + "Con Root se instala directo con KernelSU y se vuelve a conceder WRITE_SECURE_SETTINGS. "
                        + "La instalacion normal abre el instalador del sistema (acepta el aviso de Actualizar).");
        Button btnOpenLsp = ui.button("Abrir LSPosed", Ui.STYLE_GHOST);
        btnOpenLsp.setOnClickListener(v -> Intents.openLsposed(act));
        help.addView(btnOpenLsp, ui.lpMatchWrap());
    }

    View view() {
        return scroll;
    }

    void onShown() {
        refreshInstalled();
        cleanupCacheAsync();
        boolean auto = ConfigStore.prefs(act).getBoolean(ConfigStore.KEY_AUTO_CHECK_UPDATES, true);
        if (auto && !autoCheckedThisOpen && !downloading) {
            autoCheckedThisOpen = true;
            long last = ConfigStore.prefs(act).getLong(ConfigStore.KEY_LAST_AUTO_CHECK, 0L);
            long now = System.currentTimeMillis();
            if (last <= 0L || now - last >= AUTO_CHECK_MIN_INTERVAL_MS) {
                checkForUpdates(false);
            }
        }
        updateLastCheckLabel();
    }

    private void refreshInstalled() {
        tvInstalled.setText("Version instalada: v" + Diagnostics.appVersion(act)
                + " (" + Diagnostics.appVersionCode(act) + ")");
    }

    private void updateLastCheckLabel() {
        long last = ConfigStore.prefs(act).getLong(ConfigStore.KEY_LAST_AUTO_CHECK, 0L);
        if (last <= 0L) tvLastCheck.setText("Ultima comprobacion: --");
        else tvLastCheck.setText("Ultima comprobacion: " + MonitorState.formatDateTime(last));
    }

    private void cleanupCacheAsync() {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                UpdateManager.cleanupOldDownloads(act, CACHE_MAX_AGE_MS);
            }
        });
    }

    private void checkForUpdates(final boolean manual) {
        if (downloading) return;
        if (!manual && swAuto != null) refreshSwitches();
        btnCheck.setEnabled(false);
        btnViewNotes.setVisibility(View.GONE);
        btnInstallRoot.setVisibility(View.GONE);
        btnInstallNormal.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        tvStatus.setText("Consultando GitHub Releases...");
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final UpdateManager.CheckResult result = UpdateManager.checkLatestRelease(
                            act, UpdateManager.UPDATE_GITHUB_REPO);
                    ConfigStore.prefs(act).edit()
                            .putLong(ConfigStore.KEY_LAST_AUTO_CHECK, System.currentTimeMillis()).apply();
                    act.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnCheck.setEnabled(true);
                            progress.setIndeterminate(false);
                            progress.setVisibility(View.GONE);
                            updateLastCheckLabel();
                            applyResult(result, manual);
                        }
                    });
                } catch (final Exception e) {
                    final String msg = safeMessage(e);
                    act.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnCheck.setEnabled(true);
                            progress.setIndeterminate(false);
                            progress.setVisibility(View.GONE);
                            tvStatus.setText("No se pudo comprobar: " + msg);
                            tvStatus.setTextColor(ui.p.orange);
                            MonitorState.addLog(MonitorState.LEVEL_WARN, MonitorState.SRC_APP,
                                    "Actualizador: " + msg);
                        }
                    });
                }
            }
        });
    }

    private void applyResult(UpdateManager.CheckResult result, boolean manual) {
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                "Actualizador: ultima release " + result.release.tagName
                        + " (instalada v" + result.currentVersion + ")");
        lastRelease = result.release;
        tvReleaseTitle.setText(result.release.title + "  ·  " + result.release.tagName);
        String size = result.release.apkSizeBytes > 0
                ? String.format(Locale.US, "%.2f MB", result.release.apkSizeBytes / (1024.0 * 1024.0)) : "tamano ?";
        String sha = result.release.apkSha256 == null || result.release.apkSha256.isEmpty()
                ? "SHA-256: no publicado en la API" : "SHA-256: " + result.release.apkSha256.substring(0, 16) + "…";
        tvReleaseMeta.setText("APK: " + size + "  ·  " + sha);
        tvReleaseNotes.setText(result.release.changelog);
        btnViewNotes.setVisibility(View.VISIBLE);

        if (result.updateAvailable) {
            tvStatus.setText("Nueva version disponible: " + result.release.tagName
                    + " (tienes v" + result.currentVersion + ").");
            tvStatus.setTextColor(ui.p.green);
            btnInstallRoot.setVisibility(View.VISIBLE);
            btnInstallNormal.setVisibility(View.VISIBLE);
            MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                    "Actualizacion disponible: " + result.release.tagName);
            boolean alreadyNotified = result.release.tagName.equals(
                    ConfigStore.prefs(act).getString(ConfigStore.KEY_LAST_NOTIFIED_UPDATE, ""));
            if (manual || !alreadyNotified) {
                ConfigStore.prefs(act).edit()
                        .putString(ConfigStore.KEY_LAST_NOTIFIED_UPDATE, result.release.tagName).apply();
                showUpdateDialog(result.release);
            }
        } else {
            tvStatus.setText("Ya tienes la ultima version (v" + result.currentVersion + ").");
            tvStatus.setTextColor(ui.p.green);
            btnInstallRoot.setVisibility(View.GONE);
            btnInstallNormal.setVisibility(View.GONE);
        }
    }

    private void showUpdateDialog(final UpdateManager.ReleaseInfo release) {
        String sizeMb = "";
        if (release.apkSizeBytes > 0) {
            sizeMb = String.format(Locale.US, " (%.2f MB)", release.apkSizeBytes / (1024.0 * 1024.0));
        }
        String msg = "Version nueva: " + release.tagName + sizeMb
                + "\n\nNovedades:\n" + release.changelog
                + "\n\nSe verificaran SHA-256, firma y version antes de instalar.";
        new AlertDialog.Builder(act)
                .setTitle("Actualizacion disponible")
                .setMessage(msg)
                .setPositiveButton("Instalar con Root (KSU)", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        downloadAndInstall(release, true);
                    }
                })
                .setNeutralButton("Instalador normal", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        downloadAndInstall(release, false);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void downloadAndInstall(final UpdateManager.ReleaseInfo release, final boolean useRoot) {
        if (downloading) return;
        downloading = true;
        cancelDownload.set(false);
        btnCheck.setEnabled(false);
        btnViewNotes.setVisibility(View.GONE);
        btnInstallRoot.setVisibility(View.GONE);
        btnInstallNormal.setVisibility(View.GONE);
        btnCancel.setVisibility(View.VISIBLE);
        btnCancel.setEnabled(true);
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(false);
        progress.setProgress(0);
        tvStatus.setTextColor(ui.p.textMuted);
        tvStatus.setText("Descargando " + release.tagName + ": 0%");
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                "Descargando actualizacion " + release.tagName + (useRoot ? " (instalacion con Root)" : " (instalador normal)"));
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final File apkFile = UpdateManager.downloadApk(act, release,
                            new UpdateManager.ProgressListener() {
                                @Override
                                public void onProgress(final int percent, final long downloaded, final long total) {
                                    act.runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (cancelDownload.get()) return;
                                            if (percent >= 0) {
                                                progress.setIndeterminate(false);
                                                progress.setProgress(percent);
                                                tvStatus.setText("Descargando " + release.tagName + ": " + percent
                                                        + "% (" + mb(downloaded) + " / " + mb(total) + ")");
                                            } else {
                                                progress.setIndeterminate(true);
                                                tvStatus.setText("Descargando " + release.tagName + ": "
                                                        + mb(downloaded));
                                            }
                                        }
                                    });
                                }
                            }, cancelDownload);

                    act.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            progress.setIndeterminate(true);
                            tvStatus.setText("Verificando SHA-256, firma y version del APK...");
                        }
                    });
                    UpdateManager.verifyDownloadedApk(act, apkFile, release);
                    MonitorState.addLog(MonitorState.LEVEL_OK, MonitorState.SRC_APP,
                            "APK verificado: SHA-256, firma y version correctas (" + release.tagName + ")");

                    if (useRoot) {
                        act.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                btnCancel.setVisibility(View.GONE);
                                progress.setIndeterminate(true);
                                tvStatus.setText("Instalando con Root (KSU)... acepta el permiso si lo pide KernelSU.");
                            }
                        });
                        UpdateManager.installApkWithRoot(apkFile);
                        act.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                finishDownloadUi();
                                tvStatus.setText("Actualizado a " + release.tagName
                                        + ". Cierra y vuelve a abrir la app para usar la nueva version.");
                                tvStatus.setTextColor(ui.p.green);
                                Toast.makeText(act, "Actualizacion instalada", Toast.LENGTH_LONG).show();
                            }
                        });
                    } else {
                        UpdateManager.installApkStandard(act, apkFile);
                        act.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                finishDownloadUi();
                                tvStatus.setText("Descarga verificada. Abriendo instalador del sistema...");
                                tvStatus.setTextColor(ui.p.green);
                            }
                        });
                    }
                } catch (final Exception e) {
                    final String msg = safeMessage(e);
                    final boolean cancelled = cancelDownload.get();
                    act.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            finishDownloadUi();
                            if (cancelled) {
                                tvStatus.setText("Descarga cancelada. Puedes volver a intentarlo.");
                                MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                                        "Descarga de actualizacion cancelada");
                            } else {
                                tvStatus.setTextColor(ui.p.red);
                                tvStatus.setText("Error al actualizar: " + msg);
                                MonitorState.addLog(MonitorState.LEVEL_ERROR, MonitorState.SRC_APP,
                                        "Error actualizando: " + msg);
                            }
                        }
                    });
                }
            }
        });
    }

    private void finishDownloadUi() {
        downloading = false;
        cancelDownload.set(false);
        btnCheck.setEnabled(true);
        btnCancel.setVisibility(View.GONE);
        btnCancel.setEnabled(true);
        progress.setIndeterminate(false);
        progress.setVisibility(View.GONE);
        if (lastRelease != null) {
            btnViewNotes.setVisibility(View.VISIBLE);
            if (lastRelease.versionName != null && UpdateManager.compareVersions(
                    lastRelease.versionName, Diagnostics.appVersion(act)) > 0) {
                btnInstallRoot.setVisibility(View.VISIBLE);
                btnInstallNormal.setVisibility(View.VISIBLE);
            }
        }
    }

    private void cancelDownload() {
        if (!downloading) return;
        cancelDownload.set(true);
        btnCancel.setEnabled(false);
        tvStatus.setText("Cancelando descarga...");
    }

    private void refreshSwitches() {
        updatingAuto = true;
        swAuto.setChecked(ConfigStore.prefs(act).getBoolean(ConfigStore.KEY_AUTO_CHECK_UPDATES, true));
        updatingAuto = false;
    }

    private static String mb(long bytes) {
        if (bytes <= 0) return "0 KB";
        if (bytes >= 1024L * 1024L) return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
        return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
    }

    private static String safeMessage(Throwable e) {
        String m = e == null ? null : e.getMessage();
        return (m == null || m.trim().isEmpty()) ? (e == null ? "error" : e.getClass().getSimpleName()) : m;
    }

    void shutdown() {
        cancelDownload.set(true);
        executor.shutdownNow();
    }
}
