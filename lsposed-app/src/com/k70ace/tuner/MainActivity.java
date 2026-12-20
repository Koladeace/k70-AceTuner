package com.k70ace.tuner;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private boolean writeWarned = false;
    private ExecutorService updateExecutor;
    private Button updateButton;
    private ProgressBar updateProgress;
    private TextView updateStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        updateExecutor = Executors.newSingleThreadExecutor();
        prefs = ConfigStore.prefs(this);
        boolean syncOk = ConfigStore.migrateToGlobal(this);
        if (!syncOk) warnWriteOnce();

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.parseColor("#F4F7F4"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        root.setPadding(pad, pad, pad, dp(28));

        TextView title = new TextView(this);
        title.setText("K70 Ace Tuner");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.parseColor("#1B5E20"));
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Bateria y red para tu Redmi K70 (KernelSU + LSPosed)");
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        subtitle.setTextColor(Color.parseColor("#4A5B4A"));
        subtitle.setPadding(0, dp(2), 0, dp(16));
        root.addView(subtitle);

        // --- Wakelock control card ---
        LinearLayout wakeCard = addCard(root, "Control de wakelocks (LSPosed)");

        addSwitch(wakeCard, "Activar limite de wakelocks", "Interruptor general del modulo LSPosed.", ConfigStore.KEY_ENABLED, true);
        addSwitch(wakeCard, "Limitar wakelocks parciales", "Solo actua sobre PARTIAL_WAKE_LOCK de las apps en el alcance de LSPosed.", ConfigStore.KEY_CLAMP, true);
        addSwitch(wakeCard, "Limitar acquire() sin timeout", "Convierte acquire() en acquire(maximo) para que no quede retenido indefinidamente.", ConfigStore.KEY_NOARG, true);
        addSwitch(wakeCard, "Limitar acquire(timeout) largos", "Recorta tiempos de espera mayores que el maximo configurado.", ConfigStore.KEY_TIMEOUT, true);
        addSwitch(wakeCard, "Respetar wakelocks criticos", "No toca etiquetas de llamadas, VoIP, audio, GPS, WiFi, Bluetooth, camara, etc.", ConfigStore.KEY_SKIP_ESSENTIAL, true);

        TextView seekLabel = new TextView(this);
        seekLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        seekLabel.setTextColor(Color.parseColor("#1F2A1F"));
        seekLabel.setPadding(0, dp(12), 0, dp(2));
        final int initialSec = clampSec(ConfigStore.readInt(this, ConfigStore.KEY_MAX_SEC, ConfigStore.DEFAULT_MAX_SEC));
        seekLabel.setText("Duracion maxima: " + initialSec + " s");

        SeekBar seek = new SeekBar(this);
        seek.setMax(285); // 15..300 seconds
        seek.setProgress(initialSec - 15);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int sec = progress + 15;
                seekLabel.setText("Duracion maxima: " + sec + " s");
                if (fromUser) {
                    if (!ConfigStore.writeInt(MainActivity.this, ConfigStore.KEY_MAX_SEC, sec)) {
                        warnWriteOnce();
                    }
                    notifyProvider();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        wakeCard.addView(seekLabel);
        wakeCard.addView(seek);

        addText(wakeCard, "Recomendado: 60 s. Valores mas bajos ahorran mas bateria pero pueden retrasar tareas en segundo plano.", 12, "#5F6F5F", dp(8), 0);
        addText(wakeCard, "Los cambios se comparten con las apps mediante Settings.Global; pueden tardar hasta 60 s en aplicarse o aplicarse al forzar cierre de la app.", 12, "#5F6F5F", dp(4), 0);

        // --- Activation card ---
        LinearLayout helpCard = addCard(root, "Como activarlo");
        addText(helpCard,
                "1. En LSPosed, activa el modulo \"K70 Ace Tuner\".\n" +
                "2. Marca las apps cuyo alcance quieras limitar. Por defecto ya se dejan preparadas Facebook, Messenger, Instagram y TikTok; puedes anadir o quitar apps (WhatsApp, Telegram, etc.) desde LSPosed.\n" +
                "3. Fuerza el cierre de la app o reinicia para que el cambio surta efecto.\n\n" +
                "El modulo solo se carga en las apps incluidas en el alcance de LSPosed. No enciende ni apaga radios, no corta llamadas y no bloquea notificaciones.",
                13, "#334033", 0, dp(4));

        Button openLsp = new Button(this);
        openLsp.setText("Abrir LSPosed");
        openLsp.setAllCaps(false);
        openLsp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLsposed();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(10);
        helpCard.addView(openLsp, blp);

        // --- KernelSU info card ---
        LinearLayout ksuCard = addCard(root, "Modulo KernelSU (red y bateria)");
        addText(ksuCard,
                "El modulo K70 Ace Tuner aplica en cada arranque:\n" +
                "• fq_codel (qdisc) en WiFi/datos + TCP fastopen, slow-start-after-idle off y MTU probing.\n" +
                "• Escaneo WiFi siempre disponible: desactivado.\n" +
                "• Throttling de escaneos WiFi: activado y log verbose: desactivado.\n" +
                "• \"Datos moviles siempre activos\" y recomendaciones de red: desactivados.\n" +
                "• Perfil balanced por defecto: NO cambia AOD ni 120 Hz.\n\n" +
                "Perfil battery opcional (solo manual, cambia AOD y refresco a 60 Hz):\n" +
                "su -c \"sh /data/adb/modules/k70_tuner/k70ctl battery\"\n" +
                "Volver a balanced:\n" +
                "su -c \"sh /data/adb/modules/k70_tuner/k70ctl balanced\"\n" +
                "Ver estado:\n" +
                "su -c \"sh /data/adb/modules/k70_tuner/k70ctl status\"",
                13, "#334033", 0, 0);

        // --- Updates card ---
        LinearLayout updateCard = addCard(root, "Actualizaciones (GitHub Releases)");
        addText(updateCard, "Version instalada: v" + appVersion(), 13, "#334033", 0, dp(6));

        updateButton = new Button(this);
        updateButton.setText("Buscar actualizacion");
        updateButton.setAllCaps(false);
        updateButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkForUpdates();
            }
        });
        updateCard.addView(updateButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        updateProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        updateProgress.setMax(100);
        updateProgress.setVisibility(View.GONE);
        updateCard.addView(updateProgress, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        updateStatus = new TextView(this);
        updateStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        updateStatus.setTextColor(Color.parseColor("#5F6F5F"));
        updateStatus.setPadding(0, dp(4), 0, dp(4));
        updateStatus.setVisibility(View.GONE);
        updateCard.addView(updateStatus);

        addText(updateCard, "Descarga el APK desde GitHub Releases y lo instala con el instalador normal o directamente con Root (KernelSU). Repositorio: " + UpdateManager.UPDATE_GITHUB_REPO, 12, "#5F6F5F", dp(8), 0);

        addText(root, "Cambios reversibles: desinstala el modulo KernelSU (restaura ajustes) o usa k70ctl restore. Desactivar el modulo LSPosed o desmarcar apps lo revierte al instante.", 12, "#5F6F5F", dp(4), dp(4));

        scroll.addView(root);
        setContentView(scroll);
    }

    @Override
    protected void onDestroy() {
        if (updateExecutor != null) {
            updateExecutor.shutdownNow();
        }
        super.onDestroy();
    }

    private String appVersion() {
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return v == null ? "?" : v;
        } catch (Exception e) {
            return "?";
        }
    }

    private void checkForUpdates() {
        if (updateExecutor == null || updateExecutor.isShutdown()) return;
        updateButton.setEnabled(false);
        updateProgress.setIndeterminate(true);
        updateProgress.setVisibility(View.VISIBLE);
        updateStatus.setText("Buscando actualizaciones...");
        updateStatus.setVisibility(View.VISIBLE);
        updateExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final UpdateManager.CheckResult result = UpdateManager.checkLatestRelease(
                            MainActivity.this, UpdateManager.UPDATE_GITHUB_REPO);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updateButton.setEnabled(true);
                            updateProgress.setIndeterminate(false);
                            updateProgress.setVisibility(View.GONE);
                            updateStatus.setVisibility(View.VISIBLE);
                            if (result.updateAvailable) {
                                updateStatus.setText("Nueva version disponible: " + result.release.tagName);
                                showUpdateDialog(result.release);
                            } else {
                                updateStatus.setText("Ya tienes la ultima version (v" + result.currentVersion + ").");
                            }
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updateButton.setEnabled(true);
                            updateProgress.setIndeterminate(false);
                            updateProgress.setVisibility(View.GONE);
                            updateStatus.setVisibility(View.VISIBLE);
                            updateStatus.setText("No se pudo comprobar: " + safeMessage(e));
                        }
                    });
                }
            }
        });
    }

    private void showUpdateDialog(final UpdateManager.ReleaseInfo release) {
        String sizeMb = "";
        if (release.apkSizeBytes > 0) {
            sizeMb = String.format(Locale.US, " (%.2f MB)", release.apkSizeBytes / (1024.0 * 1024.0));
        }
        String msg = "Version nueva: " + release.tagName + sizeMb
                + "\n\nNovedades:\n" + release.changelog;

        new AlertDialog.Builder(this)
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
        if (updateExecutor == null || updateExecutor.isShutdown()) return;
        updateButton.setEnabled(false);
        updateProgress.setIndeterminate(false);
        updateProgress.setProgress(0);
        updateProgress.setVisibility(View.VISIBLE);
        updateStatus.setVisibility(View.VISIBLE);
        updateStatus.setText("Descargando actualizacion: 0%");
        updateExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final File apkFile = UpdateManager.downloadApk(MainActivity.this,
                            release.apkDownloadUrl, new UpdateManager.ProgressListener() {
                                @Override
                                public void onProgress(final int percent) {
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            updateProgress.setProgress(percent);
                                            updateStatus.setText("Descargando actualizacion: " + percent + "%");
                                        }
                                    });
                                }
                            });

                    if (useRoot) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                updateProgress.setIndeterminate(true);
                                updateStatus.setText("Instalando con Root (KSU)... acepta el permiso si lo pide KernelSU.");
                            }
                        });
                        String rootError = null;
                        try {
                            UpdateManager.installApkWithRoot(apkFile);
                        } catch (Exception e) {
                            rootError = safeMessage(e);
                        }
                        final String errorForUi = rootError;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                updateButton.setEnabled(true);
                                updateProgress.setIndeterminate(false);
                                updateProgress.setVisibility(View.GONE);
                                if (errorForUi == null) {
                                    Toast.makeText(MainActivity.this,
                                            "Actualizacion instalada. Cierra y abre la app.",
                                            Toast.LENGTH_LONG).show();
                                    updateStatus.setText("Actualizado a " + release.tagName
                                            + ". Cierra y vuelve a abrir la app para usar la nueva version.");
                                } else {
                                    updateStatus.setText("Fallo la instalacion con Root: " + errorForUi
                                            + ". Prueba el instalador normal.");
                                }
                            }
                        });
                    } else {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                updateButton.setEnabled(true);
                                updateProgress.setVisibility(View.GONE);
                                try {
                                    UpdateManager.installApkStandard(MainActivity.this, apkFile);
                                    updateStatus.setText("Descarga completa. Abriendo instalador...");
                                } catch (Exception e) {
                                    updateStatus.setText("No se pudo abrir el instalador: " + safeMessage(e));
                                }
                            }
                        });
                    }
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updateButton.setEnabled(true);
                            updateProgress.setIndeterminate(false);
                            updateProgress.setVisibility(View.GONE);
                            updateStatus.setText("Error al actualizar: " + safeMessage(e));
                        }
                    });
                }
            }
        });
    }

    private static String safeMessage(Throwable e) {
        String message = e.getMessage();
        return (message == null || message.trim().isEmpty()) ? e.getClass().getSimpleName() : message;
    }

    private int clampSec(int s) {
        if (s < 15) return 15;
        if (s > 300) return 300;
        return s;
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private void warnWriteOnce() {
        if (writeWarned) return;
        writeWarned = true;
        Toast.makeText(this, "No se pudo escribir la configuracion del sistema (falta WRITE_SECURE_SETTINGS).", Toast.LENGTH_LONG).show();
    }

    private void notifyProvider() {
        try {
            getContentResolver().notifyChange(ConfigProvider.URI, null);
        } catch (Throwable ignored) {
        }
    }

    private LinearLayout addCard(LinearLayout parent, String title) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        card.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(16));
        bg.setStroke(Math.max(1, dp(1)), Color.parseColor("#DDE6DD"));
        card.setBackground(bg);
        card.setElevation(dp(1));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        parent.addView(card, lp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.parseColor("#1B5E20"));
        t.setPadding(0, 0, 0, dp(8));
        card.addView(t);
        return card;
    }

    private void addSwitch(LinearLayout card, String title, String summary, final String key, boolean def) {
        Switch sw = new Switch(this);
        sw.setText(title);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        sw.setTextColor(Color.parseColor("#1F2A1F"));
        sw.setChecked(ConfigStore.readBool(this, key, def));
        sw.setPadding(0, dp(4), 0, dp(4));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!ConfigStore.writeBool(MainActivity.this, key, isChecked)) {
                warnWriteOnce();
            }
            notifyProvider();
        });
        card.addView(sw);

        TextView s = new TextView(this);
        s.setText(summary);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        s.setTextColor(Color.parseColor("#5F6F5F"));
        s.setPadding(dp(4), 0, 0, dp(6));
        card.addView(s);
    }

    private void addText(LinearLayout parent, String text, int sp, String colorHex, int top, int bottom) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(Color.parseColor(colorHex));
        tv.setLineSpacing(dp(2), 1.0f);
        tv.setPadding(0, top, 0, bottom);
        parent.addView(tv);
    }

    private void openLsposed() {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage("org.lsposed.manager");
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            Intent secret = new Intent("android.telephony.action.SECRET_CODE");
            secret.setData(Uri.parse("android_secret_code://5776733"));
            secret.setPackage("android");
            sendBroadcast(secret);
            Toast.makeText(this, "Solicitud enviada a LSPosed. Si no se abre, usa el boton Accion del modulo LSPosed en KernelSU o instala su gestor.", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "No se pudo abrir LSPosed desde aqui. Abre su gestor o usa el boton Accion en KernelSU.", Toast.LENGTH_LONG).show();
        }
    }
}
