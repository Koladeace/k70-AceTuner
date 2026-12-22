package com.k70ace.tuner;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/** Pestana Ajustes: wakelocks, diagnostico, Root, etiquetas, overrides por app y monitor HyperOS. */
final class SettingsPanel {
    private final MainActivity act;
    private final Ui ui;
    private final ScrollView scroll;
    private final LinearLayout content;

    private final Switch swEnabled, swClamp, swNoArg, swTimeout, swSkipEssential, swScreenOff, swSkipAux;
    private final SeekBar seekSec;
    private final TextView tvSec;
    private boolean updating = false;
    private boolean userSeeking = false;

    private final TextView tvPerm, tvModule, tvLsp, tvMon;
    private final Button btnGrant, btnLsp, btnClamps, btnCopyDiag;

    private final EditText etWords;
    private Button btnConservative, btnStrict;

    private final LinearLayout overridesContainer;
    private final EditText etPkg, etOverrideSec;

    private final Switch swMonitor;
    private final Switch swSaver;
    private final Switch swAutoCold;
    private final Switch swNightMode;
    private final TextView tvMonitorStatus;
    private final TextView tvLearning;
    private final EditText etNightStart;
    private final EditText etNightEnd;
    private final Button btnBatteryOpt, btnAutostart, btnNotif;

    private final TextView tvScope;
    private final LinearLayout scopeContainer;
    private final EditText etScopePkg;

    SettingsPanel(MainActivity act) {
        this.act = act;
        this.ui = act.ui;
        this.scroll = new ScrollView(act);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(ui.p.bg);
        this.content = ui.column();
        int pad = ui.dp(16);
        content.setPadding(pad, ui.dp(12), pad, ui.dp(28));
        scroll.addView(content);

        // 1) Control de wakelocks
        LinearLayout wake = ui.card(content, "Control de wakelocks (LSPosed)",
                "Los cambios se aplican al instante en apps abiertas (ContentObserver) o al reiniciarlas.");
        swEnabled = addSwitchRow(wake, "Activar limite de wakelocks", "Interruptor general del modulo LSPosed.",
                ConfigStore.KEY_ENABLED, true, "Limite de wakelocks");
        swClamp = addSwitchRow(wake, "Limitar wakelocks parciales", "Solo actua sobre PARTIAL_WAKE_LOCK de las apps en el alcance.",
                ConfigStore.KEY_CLAMP, true, "Limitar wakelocks parciales");
        swNoArg = addSwitchRow(wake, "Limitar acquire() sin timeout", "Convierte acquire() en acquire(maximo) para que no quede retenido indefinidamente.",
                ConfigStore.KEY_NOARG, true, "Limitar acquire() sin timeout");
        swTimeout = addSwitchRow(wake, "Limitar acquire(timeout) largos", "Recorta tiempos de espera mayores que el maximo configurado.",
                ConfigStore.KEY_TIMEOUT, true, "Limitar timeout largos");
        swSkipEssential = addSwitchRow(wake, "Respetar wakelocks criticos", "No toca etiquetas de llamadas, VoIP, audio, GPS, WiFi, Bluetooth, camara, etc.",
                ConfigStore.KEY_SKIP_ESSENTIAL, true, "Respetar wakelocks criticos");
        swScreenOff = addSwitchRow(wake, "Solo actuar con pantalla apagada", "Evita tocar wakelocks mientras usas el movil; actua solo en segundo plano.",
                ConfigStore.KEY_SCREEN_OFF_ONLY, ConfigStore.DEFAULT_SCREEN_OFF_ONLY, "Solo pantalla apagada");
        swSkipAux = addSwitchRow(wake, "Excluir procesos auxiliares", "Omite procesos :fbns, :pretosproc, :fdidsync, etc. Reduce el riesgo de retrasar notificaciones push.",
                ConfigStore.KEY_SKIP_AUXILIARY, ConfigStore.DEFAULT_SKIP_AUXILIARY, "Excluir procesos auxiliares");

        TextView presetLbl = ui.text("Presets rapidos", 12, ui.p.textMuted, true);
        presetLbl.setPadding(0, ui.dp(8), 0, ui.dp(6));
        wake.addView(presetLbl);
        LinearLayout presetRow = ui.row();
        presetRow.addView(presetButton("Ahorro\n30 s", 30, "Ahorro"), ui.lpWeight(1));
        addSpacer(presetRow, 8);
        presetRow.addView(presetButton("Equilibrado\n60 s", 60, "Equilibrado"), ui.lpWeight(1));
        addSpacer(presetRow, 8);
        presetRow.addView(presetButton("Notificaciones\n120 s", 120, "Notificaciones"), ui.lpWeight(1));
        wake.addView(presetRow, ui.lpMatchWrap());

        tvSec = ui.text("Duracion maxima: 60 s", 14, ui.p.text, true);
        tvSec.setPadding(0, ui.dp(14), 0, ui.dp(2));
        wake.addView(tvSec);
        seekSec = new SeekBar(act);
        seekSec.setMax(285);
        seekSec.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.p.accentDark));
        seekSec.setThumbTintList(android.content.res.ColorStateList.valueOf(ui.p.accent));
        int sec = ConfigStore.clampSeconds(ConfigStore.readInt(act, ConfigStore.KEY_MAX_SEC, ConfigStore.DEFAULT_MAX_SEC));
        seekSec.setProgress(sec - 15);
        seekSec.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                tvSec.setText("Duracion maxima: " + (progress + 15) + " s");
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                userSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                userSeeking = false;
                int s = seekBar.getProgress() + 15;
                act.saveIntSetting(ConfigStore.KEY_MAX_SEC, s, "Duracion maxima: " + s + " s");
            }
        });
        wake.addView(seekSec);
        TextView seekNote = ui.muted("15..300 s. Valores bajos ahorran mas bateria pero pueden retrasar tareas en segundo plano. Recomendado: 60 s.", 11);
        seekNote.setPadding(0, 0, 0, ui.dp(10));
        wake.addView(seekNote);
        Button btnReset = ui.button("Restablecer valores por defecto", Ui.STYLE_SECONDARY);
        btnReset.setOnClickListener(v -> confirmReset());
        wake.addView(btnReset, ui.lpMatchWrap());

        // 2) Permiso y diagnostico
        LinearLayout diag = ui.card(content, "Permiso y diagnostico",
                "Estado real del permiso, del modulo KernelSU, de LSPosed y del monitor.");
        tvPerm = addStatusLine(diag);
        tvModule = addStatusLine(diag);
        tvLsp = addStatusLine(diag);
        tvMon = addStatusLine(diag);

        LinearLayout dRow1 = ui.row();
        btnGrant = ui.button("Conceder permiso con Root", Ui.STYLE_PRIMARY);
        btnGrant.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnGrant.setOnClickListener(v -> act.grantPermissionWithRoot());
        dRow1.addView(btnGrant, ui.lpWeight(1));
        addSpacer(dRow1, 8);
        btnLsp = ui.button("Abrir LSPosed", Ui.STYLE_SECONDARY);
        btnLsp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnLsp.setOnClickListener(v -> Intents.openLsposed(act));
        dRow1.addView(btnLsp, ui.lpWeight(1));
        diag.addView(dRow1, ui.lpMatchWrap());

        LinearLayout dRow2 = ui.row();
        btnClamps = ui.button("Ultimas limitaciones", Ui.STYLE_SECONDARY);
        btnClamps.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnClamps.setOnClickListener(v -> showClampsDialog());
        dRow2.addView(btnClamps, ui.lpWeight(1));
        addSpacer(dRow2, 8);
        btnCopyDiag = ui.button("Copiar diagnostico", Ui.STYLE_SECONDARY);
        btnCopyDiag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnCopyDiag.setOnClickListener(v -> Intents.copyToClipboard(act, "Diagnostico K70",
                Diagnostics.buildReport(act)));
        dRow2.addView(btnCopyDiag, ui.lpWeight(1));
        LinearLayout.LayoutParams dRow2Lp = ui.lpMatchWrap();
        dRow2Lp.topMargin = ui.dp(8);
        diag.addView(dRow2, dRow2Lp);

        // 3) Alcance y aplicacion
        LinearLayout scope = ui.card(content, "Alcance y aplicacion inmediata",
                "Las apps abiertas detectan cambios de Settings.Global al instante. Las dormidas leen la config al arrancar.");
        TextView scopeText = ui.text("Aplicar ahora fuerza el cierre de las apps del alcance de LSPosed (Facebook, Messenger, Instagram, TikTok y las de reglas por app). HyperOS volvera a abrirlas cuando las uses con la config nueva.",
                12, ui.p.textMuted, false);
        scopeText.setPadding(0, 0, 0, ui.dp(10));
        scope.addView(scopeText);
        Button btnApply = ui.button("Aplicar ahora (reiniciar apps del alcance)", Ui.STYLE_PRIMARY);
        btnApply.setOnClickListener(v -> act.forceApplyNow());
        scope.addView(btnApply, ui.lpMatchWrap());

        // 3b) Alcance LSPosed (edicion con Root + aviso de reinicio)
        LinearLayout scopeCard = ui.card(content, "Alcance LSPosed (requiere reinicio)",
                "Anade o quita apps del alcance de LSPosed para este modulo. Se edita modules_config.db con Root (con respaldo en /data/local/tmp). LSPosed mantiene el alcance en cache en memoria: el cambio se aplica tras reiniciar el sistema; no se reinicia lspd a mano.");
        tvScope = ui.text("Alcance: pulsa \"Ver alcance actual\" (consulta Root bajo demanda).", 12, ui.p.textMuted, false);
        tvScope.setLineSpacing(ui.dp(2), 1.0f);
        scopeCard.addView(tvScope);
        scopeContainer = ui.column();
        scopeContainer.setPadding(0, ui.dp(4), 0, ui.dp(4));
        scopeCard.addView(scopeContainer, ui.lpMatchWrap());
        Button btnScopeLoad = ui.button("Ver alcance actual", Ui.STYLE_SECONDARY);
        btnScopeLoad.setOnClickListener(v -> act.loadScopeAsync(true));
        LinearLayout.LayoutParams scopeLoadLp = ui.lpMatchWrap();
        scopeLoadLp.topMargin = ui.dp(6);
        scopeCard.addView(btnScopeLoad, scopeLoadLp);
        etScopePkg = ui.input("Paquete: com.ejemplo.app");
        etScopePkg.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams scopePkgLp = ui.lpMatchWrap();
        scopePkgLp.topMargin = ui.dp(8);
        scopeCard.addView(etScopePkg, scopePkgLp);
        Button btnScopeAdd = ui.button("Anadir app al alcance (requiere reinicio)", Ui.STYLE_PRIMARY);
        btnScopeAdd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnScopeAdd.setOnClickListener(v -> confirmAddScope());
        LinearLayout.LayoutParams scopeAddLp = ui.lpMatchWrap();
        scopeAddLp.topMargin = ui.dp(8);
        scopeCard.addView(btnScopeAdd, scopeAddLp);
        TextView scopeNote = ui.muted("Las apps abiertas siguen leyendo Settings.Global al instante; para que LSPosed empiece a enganchar una app nueva o deje de hacerlo hay que reiniciar. Antes de anadir una app muy sensible (banca, pagos), revisa que el limite de wakelocks no le afecte.",
                11);
        scopeNote.setPadding(0, ui.dp(6), 0, 0);
        scopeCard.addView(scopeNote);

        // 3c) Diagnostico y reparacion de red
        LinearLayout net = ui.card(content, "Diagnostico y reparacion de red",
                "Revision y reaplicacion bajo demanda con Root. No toca WiFi 5 GHz, SIM 2, AOD ni refresco.");
        LinearLayout netRow = ui.row();
        Button btnNetDiag = ui.button("Diagnostico", Ui.STYLE_SECONDARY);
        btnNetDiag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnNetDiag.setOnClickListener(v -> act.networkDiagnose());
        netRow.addView(btnNetDiag, ui.lpWeight(1));
        addSpacer(netRow, 8);
        Button btnNetRepair = ui.button("Reparar red", Ui.STYLE_PRIMARY);
        btnNetRepair.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnNetRepair.setOnClickListener(v -> confirmNetworkRepair());
        netRow.addView(btnNetRepair, ui.lpWeight(1));
        net.addView(netRow, ui.lpMatchWrap());

        // 3d) Copias y extras
        LinearLayout extras = ui.card(content, "Copias y extras",
                "Exporta o importa ajustes y registro en JSON (selector de archivos del sistema). Ver originales muestra el respaldo de ajustes del sistema y sysctl guardado por k70ctl.");
        LinearLayout extraRow1 = ui.row();
        Button btnExport = ui.button("Exportar copia", Ui.STYLE_SECONDARY);
        btnExport.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnExport.setOnClickListener(v -> act.exportBackup());
        extraRow1.addView(btnExport, ui.lpWeight(1));
        addSpacer(extraRow1, 8);
        Button btnImport = ui.button("Importar copia", Ui.STYLE_SECONDARY);
        btnImport.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnImport.setOnClickListener(v -> act.importBackup());
        extraRow1.addView(btnImport, ui.lpWeight(1));
        extras.addView(extraRow1, ui.lpMatchWrap());
        Button btnOrig = ui.button("Ver ajustes originales", Ui.STYLE_GHOST);
        btnOrig.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnOrig.setOnClickListener(v -> act.showOriginalSettings());
        LinearLayout.LayoutParams origLp = ui.lpMatchWrap();
        origLp.topMargin = ui.dp(4);
        extras.addView(btnOrig, origLp);

        // 4) Etiquetas protegidas
        LinearLayout words = ui.card(content, "Etiquetas protegidas",
                "Si la etiqueta del wakelock contiene alguna palabra, no se modifica. Se guarda como lista separada por comas.");
        LinearLayout modeRow = ui.row();
        btnConservative = ui.button("Conservador", Ui.STYLE_SECONDARY);
        btnConservative.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnConservative.setOnClickListener(v -> applyWordsPreset(false));
        modeRow.addView(btnConservative, ui.lpWeight(1));
        addSpacer(modeRow, 8);
        btnStrict = ui.button("Estricto (mas protegido)", Ui.STYLE_SECONDARY);
        btnStrict.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnStrict.setOnClickListener(v -> applyWordsPreset(true));
        modeRow.addView(btnStrict, ui.lpWeight(1));
        words.addView(modeRow, ui.lpMatchWrap());

        etWords = new EditText(act);
        etWords.setText(ConfigStore.readString(act, ConfigStore.KEY_PROTECTED_WORDS, ConfigStore.DEFAULT_PROTECTED_WORDS));
        etWords.setTextColor(ui.p.text);
        etWords.setHintTextColor(ui.p.textMuted);
        etWords.setHint("call, voip, audio, gps, wifi...");
        etWords.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        etWords.setBackground(ui.roundedStroke(ui.p.inputBg, 12, ui.p.outline));
        etWords.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        etWords.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etWords.setMinLines(3);
        etWords.setGravity(Gravity.TOP | Gravity.START);
        LinearLayout.LayoutParams wordsLp = ui.lpMatchWrap();
        wordsLp.topMargin = ui.dp(10);
        words.addView(etWords, wordsLp);

        LinearLayout wordsBtns = ui.row();
        Button btnSaveWords = ui.button("Guardar palabras", Ui.STYLE_PRIMARY);
        btnSaveWords.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnSaveWords.setOnClickListener(v -> saveWordsFromInput());
        wordsBtns.addView(btnSaveWords, ui.lpWeight(1));
        addSpacer(wordsBtns, 8);
        Button btnRestoreWords = ui.button("Restaurar", Ui.STYLE_SECONDARY);
        btnRestoreWords.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnRestoreWords.setOnClickListener(v -> applyWordsPreset(false));
        wordsBtns.addView(btnRestoreWords, ui.lpWeight(1));
        LinearLayout.LayoutParams wordsBtnsLp = ui.lpMatchWrap();
        wordsBtnsLp.topMargin = ui.dp(8);
        words.addView(wordsBtns, wordsBtnsLp);

        // 5) Configuracion por app
        LinearLayout apps = ui.card(content, "Configuracion por app",
                "Maximo de segundos distinto por app o eximirla. Deja los segundos vacios para eximir la app (no limitar).");
        overridesContainer = ui.column();
        apps.addView(overridesContainer, ui.lpMatchWrap());
        etPkg = ui.input("Paquete: com.instagram.android");
        etPkg.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams pkgLp = ui.lpMatchWrap();
        pkgLp.topMargin = ui.dp(10);
        apps.addView(etPkg, pkgLp);
        LinearLayout addRow = ui.row();
        etOverrideSec = ui.input("Segundos 15..300 (vacio = eximir)");
        etOverrideSec.setInputType(InputType.TYPE_CLASS_NUMBER);
        addRow.addView(etOverrideSec, ui.lpWeight(1.2f));
        addSpacer(addRow, 8);
        Button btnAddOverride = ui.button("Anadir", Ui.STYLE_PRIMARY);
        btnAddOverride.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnAddOverride.setOnClickListener(v -> addOverride());
        addRow.addView(btnAddOverride, ui.lpWeight(0.8f));
        LinearLayout.LayoutParams addRowLp = ui.lpMatchWrap();
        addRowLp.topMargin = ui.dp(8);
        apps.addView(addRow, addRowLp);

        // 6) Monitor HyperOS
        LinearLayout monitor = ui.card(content, "Monitor en tiempo real (HyperOS)",
                "Servicio en primer plano con notificacion, muestreo cada 2 s, graficos y registro persistente.");
        swMonitor = new Switch(act);
        swMonitor.setText("Mantener monitor en segundo plano");
        swMonitor.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        swMonitor.setTextColor(ui.p.text);
        swMonitor.setChecked(ConfigStore.isMonitorEnabled(act));
        swMonitor.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updating) return;
            act.setMonitorEnabled(isChecked);
            refresh();
        });
        monitor.addView(swMonitor);
        swSaver = new Switch(act);
        swSaver.setText("Ahorro con pantalla apagada");
        swSaver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        swSaver.setTextColor(ui.p.text);
        swSaver.setPadding(0, ui.dp(8), 0, 0);
        swSaver.setChecked(ConfigStore.isMonitorSaverEnabled(act));
        swSaver.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updating) return;
            ConfigStore.setMonitorSaverEnabled(act, isChecked);
            refresh();
        });
        monitor.addView(swSaver);
        TextView saverNote = ui.muted("Con la pantalla apagada muestrea cada 15 s y consulta Root cada 60 s; al encenderla vuelve a 2 s. Reduce consumo y calor. Desactivalo solo si necesitas el maximo detalle en segundo plano.",
                12);
        saverNote.setPadding(ui.dp(4), 0, 0, ui.dp(8));
        monitor.addView(saverNote);

        swAutoCold = new Switch(act);
        swAutoCold.setText("Modo frio automatico (opcional)");
        swAutoCold.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        swAutoCold.setTextColor(ui.p.text);
        swAutoCold.setPadding(0, ui.dp(8), 0, 0);
        swAutoCold.setChecked(ConfigStore.isAutoColdEnabled(act));
        swAutoCold.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updating) return;
            act.setAutoColdEnabled(isChecked);
            refresh();
        });
        monitor.addView(swAutoCold);
        TextView autoColdNote = ui.muted("Desactivado por defecto. Solo activa el limite de refresco a 60 Hz (sin tocar AOD) si la bateria baja de 30 % sin cargador, la temperatura supera 42 C o de noche con pantalla apagada; se desactiva al cargar o con pantalla encendida (salvo temperatura >39.5 C) y siempre que haya un juego en primer plano. Histeresis de 90 s; solo ejecuta Root en transiciones. Para detectar juegos pide una vez acceso de uso por Root (appops).",
                12);
        autoColdNote.setPadding(ui.dp(4), 0, 0, ui.dp(8));
        monitor.addView(autoColdNote);

        swNightMode = new Switch(act);
        swNightMode.setText("Modo noche del monitor");
        swNightMode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        swNightMode.setTextColor(ui.p.text);
        swNightMode.setPadding(0, ui.dp(8), 0, 0);
        swNightMode.setChecked(ConfigStore.isNightModeEnabled(act));
        swNightMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updating) return;
            act.setNightModeEnabled(isChecked);
            refresh();
        });
        monitor.addView(swNightMode);
        TextView nightNote = ui.muted("Con ahorro y pantalla apagada dentro de la franja nocturna: muestreo cada 30 s, Root cada 2 min, KSU cada 10 min y latido cada 10 min. Franja por defecto 23:00-07:00; si dejas 00:00-00:00 o pulsas \"Franja aprendida\" se adapta con el aprendizaje local.",
                12);
        nightNote.setPadding(ui.dp(4), 0, 0, ui.dp(6));
        monitor.addView(nightNote);

        LinearLayout nightRow = ui.row();
        etNightStart = ui.input("Inicio 0-23");
        etNightStart.setInputType(InputType.TYPE_CLASS_NUMBER);
        etNightStart.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        nightRow.addView(etNightStart, ui.lpWeight(1));
        addSpacer(nightRow, 6);
        etNightEnd = ui.input("Fin 0-23");
        etNightEnd.setInputType(InputType.TYPE_CLASS_NUMBER);
        etNightEnd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        nightRow.addView(etNightEnd, ui.lpWeight(1));
        addSpacer(nightRow, 6);
        Button btnNightSave = ui.button("Guardar", Ui.STYLE_SECONDARY);
        btnNightSave.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnNightSave.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        btnNightSave.setOnClickListener(v -> saveNightWindowFromInputs());
        nightRow.addView(btnNightSave, ui.lpWeight(0.9f));
        monitor.addView(nightRow, ui.lpMatchWrap());
        Button btnNightAuto = ui.button("Franja aprendida (automatica)", Ui.STYLE_GHOST);
        btnNightAuto.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnNightAuto.setOnClickListener(v -> {
            etNightStart.clearFocus();
            etNightEnd.clearFocus();
            act.resetNightWindow();
            refresh();
            Toast.makeText(act, "Franja nocturna automatica (aprendida o 23:00-07:00)", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams nightAutoLp = ui.lpMatchWrap();
        nightAutoLp.topMargin = ui.dp(4);
        monitor.addView(btnNightAuto, nightAutoLp);

        tvLearning = ui.text("", 11, ui.p.textMuted, false);
        tvLearning.setLineSpacing(ui.dp(2), 1.0f);
        tvLearning.setPadding(ui.dp(4), ui.dp(8), 0, ui.dp(8));
        monitor.addView(tvLearning);

        TextView monNote = ui.muted("En HyperOS el sistema puede matar procesos en segundo plano. El servicio usa notificacion persistente, START_STICKY, arranque automatico y guarda el registro en archivo; aun asi conviene permitir bateria sin restricciones y Autostart.",
                12);
        monNote.setPadding(ui.dp(4), 0, 0, ui.dp(8));
        monitor.addView(monNote);
        tvMonitorStatus = ui.text("", 12, ui.p.textMuted, false);
        tvMonitorStatus.setLineSpacing(ui.dp(3), 1.0f);
        tvMonitorStatus.setPadding(0, 0, 0, ui.dp(10));
        monitor.addView(tvMonitorStatus);
        LinearLayout monRow = ui.row();
        btnBatteryOpt = ui.button("Permiso bateria", Ui.STYLE_SECONDARY);
        btnBatteryOpt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnBatteryOpt.setOnClickListener(v -> Intents.requestIgnoreBatteryOptimizations(act));
        monRow.addView(btnBatteryOpt, ui.lpWeight(1));
        addSpacer(monRow, 8);
        btnAutostart = ui.button("Autostart HyperOS", Ui.STYLE_SECONDARY);
        btnAutostart.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnAutostart.setOnClickListener(v -> Intents.openAutostart(act));
        monRow.addView(btnAutostart, ui.lpWeight(1));
        monitor.addView(monRow, ui.lpMatchWrap());
        LinearLayout monRow2 = ui.row();
        btnNotif = ui.button("Permiso notificaciones", Ui.STYLE_SECONDARY);
        btnNotif.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnNotif.setOnClickListener(v -> Intents.openNotificationSettings(act));
        monRow2.addView(btnNotif, ui.lpWeight(1));
        addSpacer(monRow2, 8);
        Button btnDetails = ui.button("Ajustes de la app", Ui.STYLE_SECONDARY);
        btnDetails.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnDetails.setOnClickListener(v -> Intents.openAppDetails(act));
        monRow2.addView(btnDetails, ui.lpWeight(1));
        LinearLayout.LayoutParams monRow2Lp = ui.lpMatchWrap();
        monRow2Lp.topMargin = ui.dp(8);
        monitor.addView(monRow2, monRow2Lp);

        rebuildOverrides();
        refreshScope();
        refresh();
    }

    View view() {
        return scroll;
    }

    void onShown() {
        if (!etWords.hasFocus()) {
            etWords.setText(ConfigStore.readString(act, ConfigStore.KEY_PROTECTED_WORDS, ConfigStore.DEFAULT_PROTECTED_WORDS));
        }
        rebuildOverrides();
        refresh();
    }

    private void addSpacer(LinearLayout row, int dp) {
        View v = new View(act);
        v.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(dp), 1));
        row.addView(v);
    }

    private Button presetButton(String label, final int sec, final String name) {
        Button b = ui.button(label, Ui.STYLE_SECONDARY);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        b.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8));
        b.setOnClickListener(v -> act.applyPreset(sec, name));
        return b;
    }

    private Switch addSwitchRow(LinearLayout card, String title, String summary, final String key,
                                boolean def, final String label) {
        Switch sw = new Switch(act);
        sw.setText(title);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        sw.setTextColor(ui.p.text);
        sw.setPadding(0, ui.dp(4), 0, 0);
        sw.setChecked(ConfigStore.readBool(act, key, def));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updating) return;
            act.saveBoolSetting(key, isChecked, label);
            if (ConfigStore.KEY_ENABLED.equals(key)) QuickTileService.refresh(act);
        });
        card.addView(sw);
        TextView s = ui.muted(summary, 12);
        s.setPadding(ui.dp(4), 0, 0, ui.dp(8));
        card.addView(s);
        return sw;
    }

    private TextView addStatusLine(LinearLayout parent) {
        TextView tv = ui.text("", 12, ui.p.textMuted, false);
        tv.setPadding(0, ui.dp(2), 0, ui.dp(2));
        parent.addView(tv);
        return tv;
    }

    void refresh() {
        updating = true;
        swEnabled.setChecked(ConfigStore.readBool(act, ConfigStore.KEY_ENABLED, true));
        swClamp.setChecked(ConfigStore.readBool(act, ConfigStore.KEY_CLAMP, true));
        swNoArg.setChecked(ConfigStore.readBool(act, ConfigStore.KEY_NOARG, true));
        swTimeout.setChecked(ConfigStore.readBool(act, ConfigStore.KEY_TIMEOUT, true));
        swSkipEssential.setChecked(ConfigStore.readBool(act, ConfigStore.KEY_SKIP_ESSENTIAL, true));
        swScreenOff.setChecked(ConfigStore.readBool(act, ConfigStore.KEY_SCREEN_OFF_ONLY, ConfigStore.DEFAULT_SCREEN_OFF_ONLY));
        swSkipAux.setChecked(ConfigStore.readBool(act, ConfigStore.KEY_SKIP_AUXILIARY, ConfigStore.DEFAULT_SKIP_AUXILIARY));
        int sec = ConfigStore.clampSeconds(ConfigStore.readInt(act, ConfigStore.KEY_MAX_SEC, ConfigStore.DEFAULT_MAX_SEC));
        if (!userSeeking) seekSec.setProgress(sec - 15);
        tvSec.setText("Duracion maxima: " + sec + " s");
        swMonitor.setChecked(ConfigStore.isMonitorEnabled(act));
        swSaver.setChecked(ConfigStore.isMonitorSaverEnabled(act));
        swAutoCold.setChecked(ConfigStore.isAutoColdEnabled(act));
        swNightMode.setChecked(ConfigStore.isNightModeEnabled(act));
        updating = false;

        int[] nightWin = LearningEngine.nightWindow(act);
        if (!etNightStart.hasFocus()) etNightStart.setText(String.valueOf(nightWin[0]));
        if (!etNightEnd.hasFocus()) etNightEnd.setText(String.valueOf(nightWin[1]));
        tvLearning.setText(LearningEngine.summary(act));

        boolean perm = KsuController.hasWriteSecureSettings(act);
        tvPerm.setText("WRITE_SECURE_SETTINGS: " + (perm ? "concedido" : "FALTA"));
        tvPerm.setTextColor(perm ? ui.p.green : ui.p.orange);
        btnGrant.setText(perm ? "Verificar permiso con Root" : "Conceder permiso con Root");

        String mod = "Modulo KernelSU: ";
        if (MonitorState.moduleVersion.isEmpty()) mod += "sin datos (requiere Root)";
        else mod += "v" + MonitorState.moduleVersion + " (" + MonitorState.moduleVersionCode + ")";
        KsuController.Status st = MonitorState.ksuStatus;
        if (st != null && st.ok) mod += " · perfil " + st.profile;
        else if (st != null && !st.error.isEmpty()) mod += " · " + st.error;
        tvModule.setText(mod);
        tvModule.setTextColor(ui.p.textMuted);

        int hooks = MonitorState.hookedCount();
        List<String> pkgs = MonitorState.hookedPackages();
        StringBuilder lsp = new StringBuilder("LSPosed: ");
        if (hooks == 0) lsp.append("sin hooks detectados aun (abre las apps del alcance)");
        else {
            lsp.append(hooks).append(" app(s) con hooks: ");
            for (int i = 0; i < pkgs.size() && i < 4; i++) {
                if (i > 0) lsp.append(", ");
                lsp.append(shortPkg(pkgs.get(i)));
            }
            if (pkgs.size() > 4) lsp.append("...");
        }
        tvLsp.setText(lsp.toString());
        tvLsp.setTextColor(hooks > 0 ? ui.p.green : ui.p.textMuted);

        tvMon.setText("Monitor: " + (MonitorState.serviceRunning ? "activo" : "detenido")
                + " · latido: " + (MonitorState.lastHeartbeatAt > 0
                ? MonitorState.formatTime(MonitorState.lastHeartbeatAt) : "--"));
        tvMon.setTextColor(MonitorState.serviceRunning ? ui.p.green : ui.p.orange);

        String mode = ConfigStore.readString(act, ConfigStore.KEY_PROTECT_MODE, ConfigStore.DEFAULT_PROTECT_MODE);
        btnConservative.setBackground(ui.rippleStroke("conservative".equals(mode) ? ui.p.chipBg : ui.p.surfaceAlt, 14,
                "conservative".equals(mode) ? ui.p.accentDark : ui.p.outline));
        btnConservative.setTextColor("conservative".equals(mode) ? ui.p.chipText : ui.p.text);
        btnStrict.setBackground(ui.rippleStroke("strict".equals(mode) ? ui.p.chipBg : ui.p.surfaceAlt, 14,
                "strict".equals(mode) ? ui.p.accentDark : ui.p.outline));
        btnStrict.setTextColor("strict".equals(mode) ? ui.p.chipText : ui.p.text);

        boolean ignoring = Diagnostics.ignoringBatteryOptimizations(act);
        boolean notif = Diagnostics.hasPostNotifications(act);
        String lastHb = MonitorState.lastHeartbeatAt > 0
                ? MonitorState.formatDateTime(MonitorState.lastHeartbeatAt) : "sin latido aun";
        tvMonitorStatus.setText("Servicio: " + (MonitorState.serviceRunning ? "activo" : "detenido")
                + "\nNotificacion: " + (notif ? "permitida" : "sin permiso")
                + "\nBateria sin restricciones: " + (ignoring ? "SI" : "NO")
                + "\nUltimo latido: " + lastHb
                + "\nNota: si HyperOS cierra el proceso, el monitor se reinicia y guarda el aviso en el registro.");
        btnBatteryOpt.setText(ignoring ? "Bateria ya sin restricciones" : "Permiso bateria");
        btnNotif.setText(notif ? "Notificaciones permitidas" : "Permitir notificaciones");
    }

    private static String shortPkg(String pkg) {
        if (pkg == null) return "?";
        int dot = pkg.lastIndexOf('.');
        return dot >= 0 && pkg.length() - dot > 1 ? pkg.substring(dot + 1) : pkg;
    }

    private void applyPresetFromActivity(int sec) {
        etWords.setText(ConfigStore.readString(act, ConfigStore.KEY_PROTECTED_WORDS, ConfigStore.DEFAULT_PROTECTED_WORDS));
        refresh();
    }

    private void applyWordsPreset(boolean strict) {
        String words = strict ? ConfigStore.STRICT_PROTECTED_WORDS : ConfigStore.DEFAULT_PROTECTED_WORDS;
        String mode = strict ? "strict" : "conservative";
        boolean ok1 = ConfigStore.writeString(act, ConfigStore.KEY_PROTECTED_WORDS, words);
        boolean ok2 = ConfigStore.writeString(act, ConfigStore.KEY_PROTECT_MODE, mode);
        if (!ok1 || !ok2) act.warnWrite();
        etWords.setText(words);
        act.notifyProvider();
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                "Etiquetas protegidas: modo " + mode + " (" + words.split(",").length + " palabras)");
        act.refreshAfterSettingChange();
        refresh();
        Toast.makeText(act, strict ? "Modo Estricto aplicado" : "Modo Conservador aplicado", Toast.LENGTH_SHORT).show();
    }

    private void saveWordsFromInput() {
        String raw = etWords.getText() == null ? "" : etWords.getText().toString().trim();
        if (raw.isEmpty()) {
            Toast.makeText(act, "La lista no puede estar vacia", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean ok = ConfigStore.writeString(act, ConfigStore.KEY_PROTECTED_WORDS, raw)
                & ConfigStore.writeString(act, ConfigStore.KEY_PROTECT_MODE, "custom");
        if (!ok) act.warnWrite();
        act.notifyProvider();
        int count = raw.split("[,;\\s]+").length;
        MonitorState.addLog(MonitorState.LEVEL_INFO, MonitorState.SRC_APP,
                "Etiquetas protegidas actualizadas (" + count + " palabras, modo custom)");
        etWords.clearFocus();
        act.refreshAfterSettingChange();
        refresh();
        Toast.makeText(act, "Etiquetas guardadas", Toast.LENGTH_SHORT).show();
    }

    private void rebuildOverrides() {
        overridesContainer.removeAllViews();
        List<String> keys = new ArrayList<>();
        JSONObject root;
        try {
            root = new JSONObject(ConfigStore.readString(act, ConfigStore.KEY_APP_OVERRIDES, ConfigStore.DEFAULT_APP_OVERRIDES));
            Iterator<String> it = root.keys();
            while (it.hasNext()) keys.add(it.next());
        } catch (Throwable t) {
            root = new JSONObject();
        }
        if (keys.isEmpty()) {
            TextView empty = ui.muted("Sin reglas por app. Ejemplo: com.instagram.android -> 20 s, o vacio para eximirla.", 12);
            empty.setPadding(0, ui.dp(2), 0, ui.dp(6));
            overridesContainer.addView(empty);
            return;
        }
        for (final String pkg : keys) {
            JSONObject o = root.optJSONObject(pkg);
            boolean enabled = o == null || o.optBoolean("enabled", true);
            int maxSec = o == null ? 0 : o.optInt("maxSec", 0);
            String desc = enabled
                    ? (maxSec > 0 ? pkg + " · maximo " + maxSec + " s" : pkg + " · por defecto")
                    : pkg + " · exenta (sin limite)";
            LinearLayout row = ui.row();
            row.setPadding(0, ui.dp(4), 0, ui.dp(4));
            TextView tv = ui.text(desc, 12, ui.p.text, false);
            row.addView(tv, ui.lpWeight(1));
            Button del = ui.button("Quitar", Ui.STYLE_DANGER);
            del.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            del.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
            del.setMinHeight(ui.dp(34));
            del.setMinimumHeight(ui.dp(34));
            del.setOnClickListener(v -> removeOverride(pkg));
            row.addView(del);
            overridesContainer.addView(row, ui.lpMatchWrap());
        }
    }

    private void addOverride() {
        String pkg = etPkg.getText() == null ? "" : etPkg.getText().toString().trim();
        if (pkg.isEmpty() || !pkg.contains(".") || pkg.contains(" ")) {
            Toast.makeText(act, "Escribe un paquete valido (ej. com.instagram.android)", Toast.LENGTH_SHORT).show();
            return;
        }
        String secRaw = etOverrideSec.getText() == null ? "" : etOverrideSec.getText().toString().trim();
        JSONObject root;
        try {
            root = new JSONObject(ConfigStore.readString(act, ConfigStore.KEY_APP_OVERRIDES, ConfigStore.DEFAULT_APP_OVERRIDES));
        } catch (Throwable t) {
            root = new JSONObject();
        }
        try {
            JSONObject o = new JSONObject();
            if (secRaw.isEmpty()) {
                o.put("enabled", false);
            } else {
                int sec;
                try {
                    sec = Integer.parseInt(secRaw);
                } catch (NumberFormatException e) {
                    Toast.makeText(act, "Segundos invalidos (15..300)", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (sec < 15 || sec > 300) {
                    Toast.makeText(act, "Usa entre 15 y 300 segundos", Toast.LENGTH_SHORT).show();
                    return;
                }
                o.put("enabled", true);
                o.put("maxSec", sec);
            }
            root.put(pkg, o);
        } catch (Throwable t) {
            Toast.makeText(act, "No se pudo crear la regla", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean ok = act.saveStringSetting(ConfigStore.KEY_APP_OVERRIDES, root.toString(),
                "Regla por app: " + pkg + (secRaw.isEmpty() ? " exenta" : " max " + secRaw + " s"));
        if (!ok) {
            // se guardo localmente; se avisa con warning de permiso
        }
        etPkg.setText("");
        etOverrideSec.setText("");
        rebuildOverrides();
    }

    private void removeOverride(String pkg) {
        try {
            JSONObject root = new JSONObject(ConfigStore.readString(act, ConfigStore.KEY_APP_OVERRIDES, ConfigStore.DEFAULT_APP_OVERRIDES));
            root.remove(pkg);
            boolean ok = act.saveStringSetting(ConfigStore.KEY_APP_OVERRIDES, root.toString(), "Regla eliminada: " + pkg);
            if (!ok) {
                // aviso ya mostrado
            }
            rebuildOverrides();
        } catch (Throwable ignored) {
        }
    }

    private void confirmReset() {
        new AlertDialog.Builder(act)
                .setTitle("Restablecer valores")
                .setMessage("Se restauraran los ajustes de wakelocks, etiquetas y reglas por app a los valores recomendados. El monitor y los permisos no cambian.")
                .setPositiveButton("Restablecer", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        act.resetDefaults();
                        etWords.setText(ConfigStore.DEFAULT_PROTECTED_WORDS);
                        rebuildOverrides();
                        refresh();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void saveNightWindowFromInputs() {
        String sRaw = etNightStart.getText() == null ? "" : etNightStart.getText().toString().trim();
        String eRaw = etNightEnd.getText() == null ? "" : etNightEnd.getText().toString().trim();
        int s, e;
        try {
            s = Integer.parseInt(sRaw);
            e = Integer.parseInt(eRaw);
        } catch (NumberFormatException ex) {
            Toast.makeText(act, "Escribe horas numericas (0-23)", Toast.LENGTH_SHORT).show();
            return;
        }
        if (s < 0 || s > 23 || e < 0 || e > 23 || s == e) {
            Toast.makeText(act, "Horas entre 0 y 23, inicio distinto de fin", Toast.LENGTH_SHORT).show();
            return;
        }
        etNightStart.clearFocus();
        etNightEnd.clearFocus();
        act.saveNightWindow(s, e);
        refresh();
        Toast.makeText(act, String.format(Locale.US, "Franja nocturna: %02d:00-%02d:00", s, e), Toast.LENGTH_SHORT).show();
    }

    void refreshScope() {
        if (scopeContainer == null || tvScope == null) return;
        scopeContainer.removeAllViews();
        List<String> pkgs = MonitorState.lspScopePackages;
        String err = MonitorState.lspScopeError;
        if (pkgs == null) {
            if (err != null && !err.isEmpty() && MonitorState.lspScopeAt > 0L) {
                tvScope.setText("Alcance: no se pudo leer (" + err + ")");
                tvScope.setTextColor(ui.p.orange);
            } else {
                tvScope.setText("Alcance: pulsa \"Ver alcance actual\" (consulta Root bajo demanda).");
                tvScope.setTextColor(ui.p.textMuted);
            }
            return;
        }
        tvScope.setText("Alcance (" + pkgs.size() + " app(s)) · actualizado "
                + MonitorState.formatTime(MonitorState.lspScopeAt)
                + "\nLos cambios de alcance requieren reiniciar el sistema.");
        tvScope.setTextColor(ui.p.text);
        if (pkgs.isEmpty()) {
            scopeContainer.addView(ui.muted("Sin apps en el alcance de este modulo.", 12));
            return;
        }
        for (final String pkg : pkgs) {
            LinearLayout row = ui.row();
            row.setPadding(0, ui.dp(3), 0, ui.dp(3));
            TextView tv = ui.text(pkg, 12, ui.p.text, false);
            row.addView(tv, ui.lpWeight(1));
            Button del = ui.button("Quitar", Ui.STYLE_DANGER);
            del.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            del.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
            del.setMinHeight(ui.dp(34));
            del.setMinimumHeight(ui.dp(34));
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmRemoveScope(pkg);
                }
            });
            row.addView(del);
            scopeContainer.addView(row, ui.lpMatchWrap());
        }
    }

    private void confirmAddScope() {
        final String pkg = etScopePkg.getText() == null ? "" : etScopePkg.getText().toString().trim();
        if (!LspScope.validPkg(pkg)) {
            Toast.makeText(act, "Paquete invalido (ej. com.ejemplo.app)", Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> pkgs = MonitorState.lspScopePackages;
        if (pkgs != null && pkgs.contains(pkg)) {
            Toast.makeText(act, "Esa app ya esta en el alcance", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(act)
                .setTitle("Anadir al alcance LSPosed")
                .setMessage("Se anadira " + pkg + " al alcance de K70 Ace Tuner en la base de datos de LSPosed (con Root y respaldo).\n\nLSPosed mantiene el alcance en cache: el cambio se aplica tras reiniciar el sistema.")
                .setPositiveButton("Anadir", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        etScopePkg.setText("");
                        act.addScopePackage(pkg);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void confirmRemoveScope(final String pkg) {
        new AlertDialog.Builder(act)
                .setTitle("Quitar del alcance LSPosed")
                .setMessage("Se quitara " + pkg + " del alcance de K70 Ace Tuner en la base de datos de LSPosed (con Root y respaldo).\n\nLSPosed mantiene el alcance en cache: el cambio se aplica tras reiniciar el sistema.")
                .setPositiveButton("Quitar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        act.removeScopePackage(pkg);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void confirmNetworkRepair() {
        new AlertDialog.Builder(act)
                .setTitle("Reparar red")
                .setMessage("Se reaplicaran sysctl, qdisc (wlan0/rmnet) y los ajustes de red del perfil actual.\n\nNo toca WiFi 5 GHz, SIM 2, AOD ni refresco.\n\nContinuar?")
                .setPositiveButton("Reparar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        act.networkRepair();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showClampsDialog() {
        Toast.makeText(act, "Leyendo logs de LSPosed con Root...", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final KsuController.RootInfo info = KsuController.pollRootInfo();
                act.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        StringBuilder sb = new StringBuilder();
                        sb.append("--- Ultimos recortes del monitor ---\n");
                        sb.append(Diagnostics.recentWakelockEvents(20));
                        sb.append("\n--- LSPosed / logcat reciente ---\n");
                        if (!info.ok) {
                            sb.append("No se pudo leer con Root: ").append(info.error).append('\n');
                        } else if (info.lspLines.isEmpty()) {
                            sb.append("Sin lineas de K70Tuner en logcat. Verifica que el modulo este activo en LSPosed y que las apps del alcance se hayan abierto.\n");
                        } else {
                            for (int i = Math.max(0, info.lspLines.size() - 25); i < info.lspLines.size(); i++) {
                                sb.append(Diagnostics.readableLspLine(info.lspLines.get(i))).append('\n');
                            }
                        }
                        final String text = sb.toString();
                        TextView msg = ui.text(text, 11, ui.p.text, false);
                        msg.setTypeface(Typeface.MONOSPACE);
                        msg.setTextIsSelectable(true);
                        msg.setPadding(ui.dp(18), ui.dp(8), ui.dp(18), ui.dp(8));
                        android.widget.ScrollView sv = new android.widget.ScrollView(act);
                        sv.addView(msg);
                        new AlertDialog.Builder(act)
                                .setTitle("Ultimas limitaciones")
                                .setView(sv)
                                .setPositiveButton("Copiar", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        Intents.copyToClipboard(act, "Ultimas limitaciones", text);
                                    }
                                })
                                .setNegativeButton("Cerrar", null)
                                .show();
                    }
                });
            }
        }, "k70-clamp-dialog").start();
    }
}
