package com.k70ace.tuner;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/** Pestana Panel: metricas, graficos en tiempo real, wakelocks y modulo KernelSU. */
final class DashboardPanel {
    private final MainActivity act;
    private final Ui ui;
    private final ScrollView scroll;
    private final LinearLayout content;

    private final MetricTile tileBattery;
    private final MetricTile tileTemp;
    private final MetricTile tileCpu;
    private final MetricTile tileRam;
    private final MetricTile tileNet;
    private final MetricTile tileScreen;

    private final ChartView chartBattery;
    private final ChartView chartTemp;
    private final ChartView chartCpu;
    private final ChartView chartRam;
    private final ChartView chartNet;
    private final TextView valBattery;
    private final TextView valTemp;
    private final TextView valCpu;
    private final TextView valRam;
    private final TextView valNet;

    private Switch swEnabled;
    private TextView tvWakelockInfo;
    private TextView tvWakelockRecent;

    private TextView tvKsuProfile;
    private TextView tvKsuDetails;
    private Button btnBalanced;
    private Button btnBattery;
    private Button btnCold;
    private Button btnRestore;
    private Button btnRefreshKsu;

    private Button btnApplyNow;
    private Button btnGrant;
    private TextView tvPermQuick;
    private Button btnColdAuto;
    private TextView tvBatteryHealth;
    private TextView tvBatteryHistory;
    private Button btnAudit;

    private boolean updatingSwitch = false;

    DashboardPanel(MainActivity act) {
        this.act = act;
        this.ui = act.ui;
        this.scroll = new ScrollView(act);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(ui.p.bg);
        this.content = ui.column();
        int pad = ui.dp(16);
        content.setPadding(pad, ui.dp(12), pad, pad + ui.dp(12));
        scroll.addView(content);

        // --- Resumen ---
        TextView sec1 = ui.sectionTitle("Resumen en tiempo real");
        sec1.setPadding(ui.dp(2), 0, 0, ui.dp(8));
        content.addView(sec1);

        LinearLayout summaryCard = ui.cardView(null, null);
        summaryCard.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
        LinearLayout.LayoutParams sclp = ui.lpMatchWrap();
        sclp.bottomMargin = ui.dp(14);
        content.addView(summaryCard, sclp);

        GridLayout grid = new GridLayout(act);
        grid.setColumnCount(2);
        summaryCard.addView(grid, ui.lpMatchWrap());
        tileBattery = new MetricTile("Bateria", ui.p.green);
        tileTemp = new MetricTile("Temperatura", ui.p.orange);
        tileCpu = new MetricTile("CPU", ui.p.blue);
        tileRam = new MetricTile("RAM", ui.p.purple);
        tileNet = new MetricTile("Red", ui.p.cyan);
        tileScreen = new MetricTile("Pantalla", ui.p.accent);
        addTile(grid, tileBattery.view, 0, 0);
        addTile(grid, tileTemp.view, 0, 1);
        addTile(grid, tileCpu.view, 1, 0);
        addTile(grid, tileRam.view, 1, 1);
        addTile(grid, tileNet.view, 2, 0);
        addTile(grid, tileScreen.view, 2, 1);

        // --- Graficos ---
        LinearLayout secRow = ui.row();
        TextView sec2 = ui.sectionTitle("Graficos en tiempo real");
        secRow.addView(sec2);
        View spacer = new View(act);
        secRow.addView(spacer, ui.lpWeight(1));
        TextView sec2b = ui.muted("ultimos 10 min", 11);
        secRow.addView(sec2b);
        LinearLayout.LayoutParams secLp = ui.lpMatchWrap();
        secLp.topMargin = ui.dp(2);
        secLp.bottomMargin = ui.dp(8);
        secRow.setPadding(ui.dp(2), 0, ui.dp(2), 0);
        content.addView(secRow, secLp);

        GridLayout chartGrid = new GridLayout(act);
        chartGrid.setColumnCount(2);
        content.addView(chartGrid, ui.lpMatchWrap());

        chartBattery = new ChartView(act);
        chartBattery.setFixedRange(0f, 100f);
        chartBattery.setGridColor(Ui.alpha(ui.p.text, 24), ui.p.textMuted);
        valBattery = addChart(chartGrid, 0, 0, "Bateria", "%", ui.p.green, chartBattery);

        chartTemp = new ChartView(act);
        chartTemp.setGridColor(Ui.alpha(ui.p.text, 24), ui.p.textMuted);
        valTemp = addChart(chartGrid, 0, 1, "Temperatura", "C", ui.p.orange, chartTemp);

        chartCpu = new ChartView(act);
        chartCpu.setFixedRange(0f, 100f);
        chartCpu.setGridColor(Ui.alpha(ui.p.text, 24), ui.p.textMuted);
        valCpu = addChart(chartGrid, 1, 0, "CPU", "%", ui.p.blue, chartCpu);

        chartRam = new ChartView(act);
        chartRam.setFixedRange(0f, 100f);
        chartRam.setGridColor(Ui.alpha(ui.p.text, 24), ui.p.textMuted);
        valRam = addChart(chartGrid, 1, 1, "RAM", "%", ui.p.purple, chartRam);

        LinearLayout netCard = ui.cardView(null, null);
        netCard.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(12));
        LinearLayout.LayoutParams nclp = ui.lpMatchWrap();
        nclp.bottomMargin = ui.dp(14);
        content.addView(netCard, nclp);
        LinearLayout netHead = ui.row();
        TextView netTitle = ui.text("Red (KB/s)", 12, ui.p.textMuted, true);
        netHead.addView(netTitle);
        View netSpacer = new View(act);
        netHead.addView(netSpacer, ui.lpWeight(1));
        valNet = ui.text("--", 13, ui.p.cyan, true);
        netHead.addView(valNet);
        netCard.addView(netHead, ui.lpMatchWrap());
        LinearLayout legend = ui.row();
        legend.setPadding(0, ui.dp(5), 0, 0);
        TextView lg1 = ui.text("● Descarga", 10, ui.p.cyan, false);
        legend.addView(lg1);
        TextView lg2 = ui.text("   ● Subida", 10, ui.p.pink, false);
        legend.addView(lg2);
        netCard.addView(legend);
        chartNet = new ChartView(act);
        chartNet.setGridColor(Ui.alpha(ui.p.text, 24), ui.p.textMuted);
        LinearLayout.LayoutParams netChartLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(84));
        netChartLp.topMargin = ui.dp(4);
        netCard.addView(chartNet, netChartLp);

        // --- Wakelocks ---
        LinearLayout wakeCard = ui.card(content, "Wakelocks (LSPosed)", "El modulo limita PARTIAL_WAKE_LOCK en las apps del alcance.");

        swEnabled = new Switch(act);
        swEnabled.setText("Limite de wakelocks activo");
        swEnabled.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        swEnabled.setTextColor(ui.p.text);
        swEnabled.setPadding(0, ui.dp(4), 0, ui.dp(4));
        swEnabled.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingSwitch) return;
            act.setWakelockEnabledFromUi(isChecked);
        });
        wakeCard.addView(swEnabled);

        tvWakelockInfo = ui.text("Hooks: sin datos aun", 12, ui.p.textMuted, false);
        tvWakelockInfo.setPadding(0, ui.dp(4), 0, ui.dp(2));
        wakeCard.addView(tvWakelockInfo);

        tvWakelockRecent = ui.text("", 12, ui.p.text, false);
        tvWakelockRecent.setLineSpacing(ui.dp(3), 1.0f);
        tvWakelockRecent.setPadding(0, ui.dp(4), 0, ui.dp(6));
        wakeCard.addView(tvWakelockRecent);

        LinearLayout wakeBtns = ui.row();
        Button btnLog = ui.button("Abrir registro", Ui.STYLE_SECONDARY);
        btnLog.setOnClickListener(v -> act.selectTab(1, "Wakelock"));
        wakeBtns.addView(btnLog, ui.lpWeight(1));
        View wSpacer = new View(act);
        wSpacer.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(10), 1));
        wakeBtns.addView(wSpacer);
        Button btnWakeSettings = ui.button("Ajustes", Ui.STYLE_SECONDARY);
        btnWakeSettings.setOnClickListener(v -> act.selectTab(2, null));
        wakeBtns.addView(btnWakeSettings, ui.lpWeight(1));
        wakeCard.addView(wakeBtns, ui.lpMatchWrap());

        // --- KernelSU ---
        LinearLayout ksuCard = ui.card(content, "Modulo KernelSU (red y bateria)",
                "Perfil balanced por defecto (no toca AOD ni 120 Hz). Battery es manual: AOD off + 60 Hz. Modo frio: baja a 60 Hz sin tocar AOD.");
        tvKsuProfile = ui.text("Perfil: --", 15, ui.p.accentDark, true);
        ksuCard.addView(tvKsuProfile);
        tvKsuDetails = ui.text("Consultando estado con Root...", 12, ui.p.textMuted, false);
        tvKsuDetails.setLineSpacing(ui.dp(3), 1.0f);
        tvKsuDetails.setPadding(0, ui.dp(5), 0, ui.dp(10));
        ksuCard.addView(tvKsuDetails);

        LinearLayout ksuRow1 = ui.row();
        btnBalanced = ui.button("Balanced", Ui.STYLE_PRIMARY);
        btnBalanced.setOnClickListener(v -> act.applyKsuProfile("balanced"));
        ksuRow1.addView(btnBalanced, ui.lpWeight(1));
        View kSpacer1 = new View(act);
        kSpacer1.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(10), 1));
        ksuRow1.addView(kSpacer1);
        btnBattery = ui.button("Battery", Ui.STYLE_SECONDARY);
        btnBattery.setOnClickListener(v -> act.applyKsuProfile("battery"));
        ksuRow1.addView(btnBattery, ui.lpWeight(1));
        ksuCard.addView(ksuRow1, ui.lpMatchWrap());

        btnCold = ui.button("Modo frio (60 Hz): --", Ui.STYLE_SECONDARY);
        btnCold.setOnClickListener(v -> {
            KsuController.Status st = MonitorState.ksuStatus;
            boolean current = st != null && st.ok && st.coldMode;
            act.applyColdMode(!current);
        });
        LinearLayout.LayoutParams coldLp = ui.lpMatchWrap();
        coldLp.topMargin = ui.dp(8);
        ksuCard.addView(btnCold, coldLp);

        btnColdAuto = ui.button("Modo frio automatico: --", Ui.STYLE_SECONDARY);
        btnColdAuto.setOnClickListener(v -> act.setAutoColdEnabled(!ConfigStore.isAutoColdEnabled(act)));
        LinearLayout.LayoutParams coldAutoLp = ui.lpMatchWrap();
        coldAutoLp.topMargin = ui.dp(8);
        ksuCard.addView(btnColdAuto, coldAutoLp);

        LinearLayout ksuRow2 = ui.row();
        btnRestore = ui.button("Restaurar", Ui.STYLE_DANGER);
        btnRestore.setOnClickListener(v -> act.restoreKsu());
        ksuRow2.addView(btnRestore, ui.lpWeight(1));
        View kSpacer2 = new View(act);
        kSpacer2.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(10), 1));
        ksuRow2.addView(kSpacer2);
        btnRefreshKsu = ui.button("Actualizar", Ui.STYLE_SECONDARY);
        btnRefreshKsu.setOnClickListener(v -> act.refreshKsuAsync());
        ksuRow2.addView(btnRefreshKsu, ui.lpWeight(1));
        LinearLayout.LayoutParams ksuRow2Lp = ui.lpMatchWrap();
        ksuRow2Lp.topMargin = ui.dp(10);
        ksuCard.addView(ksuRow2, ksuRow2Lp);

        // --- Salud de bateria ---
        LinearLayout batCard = ui.card(content, "Salud de bateria (informativo)",
                "Lecturas de sysfs via k70ctl status. El limite de carga del fabricante se muestra pero no se modifica. El historial se guarda cada 30 min con el monitor activo.");
        tvBatteryHealth = ui.text("Consultando con Root...", 12, ui.p.textMuted, false);
        tvBatteryHealth.setLineSpacing(ui.dp(3), 1.0f);
        batCard.addView(tvBatteryHealth);
        tvBatteryHistory = ui.text("", 12, ui.p.textMuted, false);
        tvBatteryHistory.setPadding(0, ui.dp(6), 0, ui.dp(8));
        batCard.addView(tvBatteryHistory);
        btnAudit = ui.button("Auditor de consumo (bajo demanda)", Ui.STYLE_PRIMARY);
        btnAudit.setOnClickListener(v -> act.runBatteryAudit());
        batCard.addView(btnAudit, ui.lpMatchWrap());
        TextView auditNote = ui.muted("El auditor ejecuta dumpsys batterystats con Root solo cuando lo pides; no se ejecuta en segundo plano.", 11);
        auditNote.setPadding(0, ui.dp(6), 0, 0);
        batCard.addView(auditNote);

        // --- Acciones rapidas ---
        LinearLayout quickCard = ui.card(content, "Acciones rapidas",
                "Aplicar ahora reinicia las apps del alcance para que lean la configuracion al instante.");
        tvPermQuick = ui.text("WRITE_SECURE_SETTINGS: --", 12, ui.p.textMuted, true);
        tvPermQuick.setPadding(0, 0, 0, ui.dp(8));
        quickCard.addView(tvPermQuick);

        btnApplyNow = ui.button("Aplicar ahora (reiniciar apps del alcance)", Ui.STYLE_PRIMARY);
        btnApplyNow.setOnClickListener(v -> act.forceApplyNow());
        quickCard.addView(btnApplyNow, ui.lpMatchWrap());

        btnGrant = ui.button("Conceder permiso con Root", Ui.STYLE_SECONDARY);
        btnGrant.setOnClickListener(v -> act.grantPermissionWithRoot());
        LinearLayout.LayoutParams grantLp = ui.lpMatchWrap();
        grantLp.topMargin = ui.dp(10);
        quickCard.addView(btnGrant, grantLp);

        Button btnOpenLog = ui.button("Abrir registro en tiempo real", Ui.STYLE_GHOST);
        btnOpenLog.setOnClickListener(v -> act.selectTab(1, null));
        LinearLayout.LayoutParams logLp = ui.lpMatchWrap();
        logLp.topMargin = ui.dp(4);
        quickCard.addView(btnOpenLog, logLp);
    }

    View view() {
        return scroll;
    }

    private void addTile(GridLayout grid, View tile, int row, int col) {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                GridLayout.spec(row), GridLayout.spec(col, 1f));
        lp.width = 0;
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        tile.setLayoutParams(lp);
        grid.addView(tile);
    }

    private TextView addChart(GridLayout grid, int row, int col, String title, String unit,
                              int color, ChartView chart) {
        LinearLayout card = ui.column();
        card.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        card.setBackground(ui.roundedStroke(ui.p.surface, 16, ui.p.outline));
        card.setElevation(ui.dp(1));
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                GridLayout.spec(row), GridLayout.spec(col, 1f));
        lp.width = 0;
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        card.setLayoutParams(lp);

        LinearLayout head = ui.row();
        TextView t = ui.text(title, 11, ui.p.textMuted, true);
        head.addView(t);
        View sp = new View(act);
        head.addView(sp, ui.lpWeight(1));
        TextView val = ui.text("-- " + unit, 12, color, true);
        head.addView(val);
        card.addView(head, ui.lpMatchWrap());
        LinearLayout.LayoutParams chartLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(76));
        chartLp.topMargin = ui.dp(4);
        card.addView(chart, chartLp);
        grid.addView(card);
        return val;
    }

    void refresh() {
        MonitorState.Sample s = MonitorState.latestSample();
        if (s != null) {
            tileBattery.set(String.format(Locale.US, "%.0f%%", s.batteryPct),
                    batterySub(s), ui.p.green);
            tileTemp.set(String.format(Locale.US, "%.1f C", s.batteryTempC), "Bateria", ui.p.orange);
            tileCpu.set(s.cpuPct >= 0 ? Math.round(s.cpuPct) + "%" : "--", "uso actual", ui.p.blue);
            tileRam.set(Math.round(s.memPct) + "%", formatGb(s.memUsedMb) + " / " + formatGb(s.memTotalMb), ui.p.purple);
            tileNet.set("↓ " + formatRate(s.netRxKBps), "↑ " + formatRate(s.netTxKBps) + " · " + s.netType, ui.p.cyan);
            tileScreen.set(s.screenOn ? "Encendida" : "Apagada", "pantalla", ui.p.accent);

            valBattery.setText(Math.round(s.batteryPct) + " %");
            valTemp.setText(String.format(Locale.US, "%.1f C", s.batteryTempC));
            valCpu.setText(s.cpuPct >= 0 ? Math.round(s.cpuPct) + " %" : "--");
            valRam.setText(Math.round(s.memPct) + " %");
            valNet.setText("↓ " + formatRate(s.netRxKBps) + "  ↑ " + formatRate(s.netTxKBps));
        } else {
            tileBattery.set("--", "esperando datos", ui.p.green);
            tileTemp.set("--", "esperando datos", ui.p.orange);
            tileCpu.set("--", "esperando datos", ui.p.blue);
            tileRam.set("--", "esperando datos", ui.p.purple);
            tileNet.set("--", "esperando datos", ui.p.cyan);
            tileScreen.set("--", "esperando datos", ui.p.accent);
            valBattery.setText("-- %");
            valTemp.setText("-- C");
            valCpu.setText("--");
            valRam.setText("-- %");
            valNet.setText("--");
        }

        List<MonitorState.Sample> samples = MonitorState.sampleSnapshot();
        int n = samples.size();
        float[] battery = new float[n];
        float[] temp = new float[n];
        float[] cpu = new float[n];
        float[] ram = new float[n];
        float[] rx = new float[n];
        float[] tx = new float[n];
        for (int i = 0; i < n; i++) {
            MonitorState.Sample p = samples.get(i);
            battery[i] = p.batteryPct;
            temp[i] = p.batteryTempC;
            cpu[i] = p.cpuPct;
            ram[i] = p.memPct;
            rx[i] = p.netRxKBps;
            tx[i] = p.netTxKBps;
        }
        chartBattery.setData(battery);
        chartTemp.setData(temp);
        chartCpu.setData(cpu);
        chartRam.setData(ram);
        chartNet.setTwoSeries(rx, tx, ui.p.cyan, ui.p.pink);

        // Wakelocks
        updatingSwitch = true;
        swEnabled.setChecked(ConfigStore.readBool(act, ConfigStore.KEY_ENABLED, true));
        updatingSwitch = false;
        int hooks = MonitorState.hookedCount();
        String lsp = MonitorState.lsposedStatus;
        tvWakelockInfo.setText("Hooks detectados en " + hooks + " app(s) · " + (lsp == null ? "sin datos" : lsp));
        List<MonitorState.LogEntry> logs = MonitorState.logSnapshot();
        StringBuilder recent = new StringBuilder();
        int count = 0;
        for (int i = logs.size() - 1; i >= 0 && count < 4; i--) {
            MonitorState.LogEntry e = logs.get(i);
            if (!MonitorState.SRC_WAKELOCK.equals(e.source)) continue;
            if (recent.length() > 0) recent.insert(0, "\n");
            recent.insert(0, MonitorState.formatTime(e.time) + "  " + truncate(e.message, 86));
            count++;
        }
        tvWakelockRecent.setText(recent.length() == 0
                ? "Sin recortes registrados todavia. Abre Facebook/Instagram o espera actividad."
                : recent.toString());

        // KSU
        KsuController.Status st = MonitorState.ksuStatus;
        if (st == null) {
            tvKsuProfile.setText("Perfil: consultando...");
            tvKsuDetails.setText("Root se consulta en segundo plano; si KernelSU pide permiso, aceptalo.");
            btnCold.setText("Modo frio (60 Hz): --");
            btnCold.setBackground(ui.rippleStroke(ui.p.surfaceAlt, 14, ui.p.outline));
            btnCold.setTextColor(ui.p.text);
        } else if (!st.ok) {
            tvKsuProfile.setText("Perfil: sin datos (" + safe(st.error) + ")");
            tvKsuDetails.setText("No se pudo leer k70ctl status. Verifica Root/KernelSU y que el modulo k70_tuner este activo.");
            btnCold.setText("Modo frio (60 Hz): --");
            btnCold.setBackground(ui.rippleStroke(ui.p.surfaceAlt, 14, ui.p.outline));
            btnCold.setTextColor(ui.p.text);
        } else {
            tvKsuProfile.setText("Perfil: " + st.profile);
            btnCold.setText("Modo frio (60 Hz): " + (st.coldMode ? "ACTIVADO" : "DESACTIVADO"));
            btnCold.setBackground(ui.ripple(st.coldMode ? ui.p.primaryBg : ui.p.surfaceAlt, 14));
            btnCold.setTextColor(st.coldMode ? ui.p.primaryText : ui.p.text);
            StringBuilder sb = new StringBuilder();
            sb.append("qdisc wlan0: ").append(shortQdisc(st.wlanQdisc)).append('\n');
            sb.append("sysctl: default_qdisc=").append(val(st.sysctl, "net.core.default_qdisc"))
                    .append(" · fastopen=").append(val(st.sysctl, "net.ipv4.tcp_fastopen"))
                    .append(" · mtu_probing=").append(val(st.sysctl, "net.ipv4.tcp_mtu_probing")).append('\n');
            sb.append("globales: recomendaciones_red=").append(val(st.settings, "network_recommendations_enabled"))
                    .append(" · datos_siempre_on=").append(val(st.settings, "mobile_data_always_on"))
                    .append(" · scan_siempre=").append(val(st.settings, "wifi_scan_always_enabled")).append('\n');
            sb.append("refresco: peak=").append(val(st.settings, "peak_refresh_rate"))
                    .append(" Hz · min=").append(val(st.settings, "min_refresh_rate"))
                    .append(" · AOD=").append(val(st.settings, "ambient_enabled")).append('\n');
            sb.append("modo frio: efectivo=").append(st.coldMode ? "ON" : "OFF")
                    .append(" · manual=").append(st.coldManual ? "ON" : "OFF")
                    .append(" · auto=").append(st.coldAuto ? "ON" : "OFF");
            if (!st.moduleVersion.isEmpty()) sb.append('\n').append("Modulo KSU: v").append(st.moduleVersion)
                    .append(" (").append(st.moduleVersionCode).append(")");
            tvKsuDetails.setText(sb.toString());
        }
        updateBatteryInfo(st);

        boolean autoColdPref = ConfigStore.isAutoColdEnabled(act);
        boolean coldAutoOn = st != null && st.ok && st.coldAuto;
        btnColdAuto.setText("Modo frio automatico (app): " + (autoColdPref ? "ACTIVADO" : "DESACTIVADO")
                + (coldAutoOn ? " · frio auto ON" : ""));
        btnColdAuto.setBackground(ui.rippleStroke(autoColdPref ? ui.p.chipBg : ui.p.surfaceAlt, 14,
                autoColdPref ? ui.p.accentDark : ui.p.outline));
        btnColdAuto.setTextColor(autoColdPref ? ui.p.chipText : ui.p.text);
        tvBatteryHistory.setText(BatteryHistory.summary(act));

        // Permiso / acciones
        boolean hasPerm = KsuController.hasWriteSecureSettings(act);
        tvPermQuick.setText("WRITE_SECURE_SETTINGS: " + (hasPerm ? "concedido" : "FALTA (pulsa el boton de abajo)")
                + " · notificaciones: " + (Diagnostics.hasPostNotifications(act) ? "OK" : "sin permiso"));
        tvPermQuick.setTextColor(hasPerm ? ui.p.green : ui.p.orange);
        btnGrant.setText(hasPerm ? "Verificar permiso con Root" : "Conceder permiso con Root");
    }

    private void updateBatteryInfo(KsuController.Status st) {
        if (st == null || !st.ok) {
            tvBatteryHealth.setText("Salud: sin datos (Root/KernelSU no respondio aun)");
            tvBatteryHealth.setTextColor(ui.p.textMuted);
            return;
        }
        java.util.Map<String, String> b = st.battery;
        if (b == null || b.isEmpty()) {
            tvBatteryHealth.setText("Salud: el modulo no devolvio la seccion de bateria (actualiza el modulo KernelSU)");
            tvBatteryHealth.setTextColor(ui.p.orange);
            return;
        }
        String health = val(b, "health");
        String cycles = val(b, "cycle_count");
        String full = val(b, "charge_full_uah");
        String design = val(b, "charge_full_design_uah");
        String pct = val(b, "salud_pct");
        String cap = val(b, "capacity");
        String status = val(b, "status");
        String tempDec = val(b, "temp_decic");
        String curr = val(b, "current_now_ua");
        String volt = val(b, "voltage_now_uv");
        String ccl = val(b, "charge_control_limit");
        String cclMax = val(b, "charge_control_limit_max");
        StringBuilder sb = new StringBuilder();
        sb.append("Salud: ").append(health).append(" · ciclos: ").append(cycles);
        if (!"--".equals(pct)) sb.append(" · capacidad ").append(pct).append("%");
        if (!"--".equals(full) && !"--".equals(design)) {
            sb.append(" (").append(uahToMah(full)).append(" / ").append(uahToMah(design)).append(" mAh)");
        }
        sb.append('\n').append("Carga: ").append(cap).append("% · ").append(status)
                .append(" · ").append(decicToC(tempDec)).append(" C")
                .append(" · ").append(uaToMa(curr)).append(" mA")
                .append(" · ").append(uvToV(volt)).append(" V");
        sb.append('\n').append("Limite de carga: ").append(ccl).append(" / ").append(cclMax)
                .append(" (solo informativo; no se modifica)");
        tvBatteryHealth.setText(sb.toString());
        tvBatteryHealth.setTextColor(ui.p.text);
    }

    private static String uahToMah(String uah) {
        try {
            return String.format(Locale.US, "%.0f", Long.parseLong(uah.trim()) / 1000.0);
        } catch (Throwable t) {
            return "--";
        }
    }

    private static String decicToC(String decic) {
        try {
            return String.format(Locale.US, "%.1f", Long.parseLong(decic.trim()) / 10.0);
        } catch (Throwable t) {
            return "--";
        }
    }

    private static String uaToMa(String ua) {
        try {
            return String.format(Locale.US, "%.0f", Long.parseLong(ua.trim()) / 1000.0);
        } catch (Throwable t) {
            return "--";
        }
    }

    private static String uvToV(String uv) {
        try {
            return String.format(Locale.US, "%.2f", Long.parseLong(uv.trim()) / 1000000.0);
        } catch (Throwable t) {
            return "--";
        }
    }

    private static String batterySub(MonitorState.Sample s) {
        if (s.charging) {
            return String.format(Locale.US, "Cargando · %.1f W", s.batteryPowerW);
        }
        return String.format(Locale.US, "Descargando · %.0f mA", Math.abs(s.batteryCurrentMa));
    }

    private static String formatGb(long mb) {
        return String.format(Locale.US, "%.1f GB", mb / 1024f);
    }

    private static String formatRate(float kb) {
        if (kb >= 1024f) return String.format(Locale.US, "%.1f MB/s", kb / 1024f);
        return String.format(Locale.US, "%.0f KB/s", kb);
    }

    private static String shortQdisc(String q) {
        if (q == null || q.isEmpty()) return "--";
        return q.length() > 48 ? q.substring(0, 48) + "..." : q;
    }

    private static String val(java.util.Map<String, String> map, String key) {
        if (map == null) return "--";
        String v = map.get(key);
        return v == null || v.isEmpty() || "null".equals(v) ? "--" : v;
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static String safe(String s) {
        if (s == null || s.trim().isEmpty()) return "error";
        return s.length() > 48 ? s.substring(0, 47) + "…" : s;
    }

    private final class MetricTile {
        final LinearLayout view;
        final TextView value;
        final TextView sub;

        MetricTile(String label, int accent) {
            view = ui.column();
            view.setPadding(ui.dp(10), ui.dp(9), ui.dp(10), ui.dp(9));
            view.setBackground(ui.rounded(ui.p.surfaceAlt, 14));
            LinearLayout top = ui.row();
            View dot = new View(act);
            dot.setBackground(ui.rounded(accent, 10));
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(ui.dp(7), ui.dp(7));
            dotLp.rightMargin = ui.dp(6);
            top.addView(dot, dotLp);
            TextView l = ui.text(label, 11, ui.p.textMuted, true);
            top.addView(l);
            view.addView(top, ui.lpMatchWrap());
            value = ui.text("--", 18, ui.p.text, true);
            value.setPadding(0, ui.dp(3), 0, 0);
            view.addView(value);
            sub = ui.text("", 10, ui.p.textMuted, false);
            sub.setPadding(0, ui.dp(1), 0, 0);
            sub.setMaxLines(1);
            view.addView(sub);
        }

        void set(String v, String s, int ignoredColor) {
            value.setText(v);
            sub.setText(s);
        }
    }
}
