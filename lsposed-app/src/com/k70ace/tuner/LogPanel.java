package com.k70ace.tuner;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pestana Registro: visor en tiempo real con filtros, auto-scroll, copiar y compartir. */
final class LogPanel {
    private static final String[] FILTERS = new String[] { "Todos", "Wakelock", "KSU", "Red", "Sistema" };

    private final MainActivity act;
    private final Ui ui;
    private final LinearLayout root;
    private final TextView[] chips = new TextView[FILTERS.length];
    private final TextView tvInfo;
    private final TextView tvLog;
    private final ScrollView logScroll;
    private final Switch swAuto;

    private int filterIndex = 0;
    private long lastVersion = -1L;
    private boolean autoScroll = true;

    LogPanel(MainActivity act) {
        this.act = act;
        this.ui = act.ui;
        root = ui.column();
        root.setBackgroundColor(ui.p.bg);
        int pad = ui.dp(12);
        root.setPadding(pad, ui.dp(10), pad, pad);

        HorizontalScrollView hsv = new HorizontalScrollView(act);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = ui.row();
        for (int i = 0; i < FILTERS.length; i++) {
            final int idx = i;
            TextView chip = ui.text(FILTERS[i], 12, ui.p.chipMutedText, true);
            chip.setPadding(ui.dp(12), ui.dp(7), ui.dp(12), ui.dp(7));
            chip.setOnClickListener(v -> setFilterIndex(idx));
            LinearLayout.LayoutParams lp = ui.lpWrapWrap();
            lp.rightMargin = ui.dp(8);
            chipRow.addView(chip, lp);
            chips[i] = chip;
        }
        hsv.addView(chipRow);
        root.addView(hsv, ui.lpMatchWrap());
        updateChipStyles();

        LinearLayout infoRow = ui.row();
        infoRow.setPadding(0, ui.dp(8), 0, ui.dp(8));
        tvInfo = ui.text("Sin eventos", 11, ui.p.textMuted, false);
        tvInfo.setSingleLine(true);
        infoRow.addView(tvInfo, ui.lpWeight(1));
        swAuto = new Switch(act);
        swAuto.setText("Auto-scroll");
        swAuto.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        swAuto.setTextColor(ui.p.textMuted);
        swAuto.setChecked(autoScroll);
        swAuto.setOnCheckedChangeListener((buttonView, isChecked) -> {
            autoScroll = isChecked;
            if (autoScroll) scrollToBottom();
        });
        infoRow.addView(swAuto);
        root.addView(infoRow, ui.lpMatchWrap());

        logScroll = new ScrollView(act);
        logScroll.setBackground(ui.rounded(ui.p.logBg, 16));
        logScroll.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        logScroll.setFillViewport(true);
        tvLog = new TextView(act);
        tvLog.setTypeface(Typeface.MONOSPACE);
        tvLog.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tvLog.setTextColor(ui.p.logText);
        tvLog.setLineSpacing(ui.dp(3), 1.0f);
        tvLog.setText("Esperando eventos del monitor...\n\nSi el monitor esta detenido, activalo en Ajustes > Monitor en tiempo real.");
        logScroll.addView(tvLog);
        LinearLayout.LayoutParams logLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        logLp.topMargin = ui.dp(2);
        logLp.bottomMargin = ui.dp(10);
        root.addView(logScroll, logLp);

        LinearLayout actions = ui.row();
        Button btnCopy = ui.button("Copiar", Ui.STYLE_SECONDARY);
        btnCopy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnCopy.setOnClickListener(v -> {
            String text = buildPlainText();
            Intents.copyToClipboard(act, "Registro K70", text);
        });
        actions.addView(btnCopy, ui.lpWeight(1));
        View sp1 = new View(act);
        sp1.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(8), 1));
        actions.addView(sp1);
        Button btnShare = ui.button("Compartir", Ui.STYLE_SECONDARY);
        btnShare.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnShare.setOnClickListener(v -> Intents.shareText(act, "Registro K70 Ace Tuner", buildPlainText()));
        actions.addView(btnShare, ui.lpWeight(1));
        View sp2 = new View(act);
        sp2.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(8), 1));
        actions.addView(sp2);
        Button btnClear = ui.button("Limpiar", Ui.STYLE_DANGER);
        btnClear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnClear.setOnClickListener(v -> confirmClear());
        actions.addView(btnClear, ui.lpWeight(1));
        root.addView(actions, ui.lpMatchWrap());
    }

    View view() {
        return root;
    }

    void setFilter(String name) {
        if (name == null) return;
        for (int i = 0; i < FILTERS.length; i++) {
            if (FILTERS[i].equalsIgnoreCase(name)) {
                setFilterIndex(i);
                return;
            }
        }
    }

    private void setFilterIndex(int idx) {
        if (idx < 0 || idx >= FILTERS.length) return;
        filterIndex = idx;
        lastVersion = -1L;
        updateChipStyles();
    }

    private void updateChipStyles() {
        for (int i = 0; i < chips.length; i++) {
            boolean on = i == filterIndex;
            chips[i].setBackground(ui.rounded(on ? ui.p.chipBg : ui.p.chipMutedBg, 20));
            chips[i].setTextColor(on ? ui.p.chipText : ui.p.chipMutedText);
        }
    }

    private boolean matches(MonitorState.LogEntry e) {
        switch (filterIndex) {
            case 1:
                return MonitorState.SRC_WAKELOCK.equals(e.source);
            case 2:
                return MonitorState.SRC_KSU.equals(e.source);
            case 3:
                return MonitorState.SRC_NETWORK.equals(e.source);
            case 4:
                return MonitorState.SRC_SYSTEM.equals(e.source)
                        || MonitorState.SRC_MONITOR.equals(e.source)
                        || MonitorState.SRC_APP.equals(e.source);
            default:
                return true;
        }
    }

    void refresh() {
        long version = MonitorState.logVersion();
        if (version == lastVersion) return;
        lastVersion = version;

        List<MonitorState.LogEntry> all = MonitorState.logSnapshot();
        List<MonitorState.LogEntry> visible = new ArrayList<>();
        for (MonitorState.LogEntry e : all) {
            if (matches(e)) visible.add(e);
        }
        int start = Math.max(0, visible.size() - 300);
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (int i = start; i < visible.size(); i++) {
            appendLine(sb, visible.get(i));
        }
        if (sb.length() == 0) {
            sb.append("Sin eventos para el filtro \"").append(FILTERS[filterIndex]).append("\".\n\n");
            sb.append("El monitor muestrea cada 2 s y los eventos de LSPosed/KernelSU se leen con Root cada pocos segundos.");
        }
        tvLog.setText(sb);
        String updated = MonitorState.formatTime(System.currentTimeMillis());
        String hb = MonitorState.lastHeartbeatAt > 0
                ? " · latido " + MonitorState.formatTime(MonitorState.lastHeartbeatAt) : "";
        tvInfo.setText(visible.size() + " eventos · filtro " + FILTERS[filterIndex]
                + " · " + updated + hb);
        if (autoScroll) scrollToBottom();
    }

    private void appendLine(SpannableStringBuilder sb, MonitorState.LogEntry e) {
        int start = sb.length();
        sb.append(MonitorState.formatTime(e.time)).append("  ");
        sb.setSpan(new ForegroundColorSpan(ui.p.logMuted), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        int srcStart = sb.length();
        sb.append('[').append(e.source).append("] ");
        int srcColor = sourceColor(e.source);
        sb.setSpan(new ForegroundColorSpan(srcColor), srcStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new StyleSpan(Typeface.BOLD), srcStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        int msgStart = sb.length();
        sb.append(e.message).append('\n');
        int msgColor = messageColor(e.level);
        sb.setSpan(new ForegroundColorSpan(msgColor), msgStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (MonitorState.LEVEL_ERROR.equals(e.level) || MonitorState.LEVEL_WARN.equals(e.level)) {
            sb.setSpan(new StyleSpan(Typeface.BOLD), msgStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private int sourceColor(String source) {
        if (MonitorState.SRC_WAKELOCK.equals(source)) return 0xFF34D399;
        if (MonitorState.SRC_KSU.equals(source)) return 0xFFFBBF24;
        if (MonitorState.SRC_NETWORK.equals(source)) return 0xFF22D3EE;
        if (MonitorState.SRC_MONITOR.equals(source)) return 0xFFA78BFA;
        if (MonitorState.SRC_APP.equals(source)) return 0xFFF472B6;
        return 0xFF93C5FD;
    }

    private int messageColor(String level) {
        if (MonitorState.LEVEL_ERROR.equals(level)) return 0xFFFCA5A5;
        if (MonitorState.LEVEL_WARN.equals(level)) return 0xFFFDE68A;
        if (MonitorState.LEVEL_OK.equals(level)) return 0xFFA7F3D0;
        if (MonitorState.LEVEL_DEBUG.equals(level)) return 0xFF94A3B8;
        return 0xFFD1FAE5;
    }

    private String buildPlainText() {
        List<MonitorState.LogEntry> all = MonitorState.logSnapshot();
        StringBuilder sb = new StringBuilder();
        sb.append("K70 Ace Tuner · registro ").append(FILTERS[filterIndex]).append(" · ")
                .append(MonitorState.formatDateTime(System.currentTimeMillis())).append('\n');
        for (MonitorState.LogEntry e : all) {
            if (!matches(e)) continue;
            sb.append(MonitorState.formatDateTime(e.time)).append(" [").append(e.level).append("] ")
                    .append(e.source).append(": ").append(e.message).append('\n');
        }
        return sb.toString();
    }

    private void scrollToBottom() {
        logScroll.post(new Runnable() {
            @Override
            public void run() {
                logScroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    private void confirmClear() {
        new AlertDialog.Builder(act)
                .setTitle("Limpiar registro")
                .setMessage("Se borrara el historial en memoria y el archivo guardado. El monitor seguira activo.")
                .setPositiveButton("Limpiar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        MonitorState.clearLogs();
                        lastVersion = -1L;
                        refresh();
                        Toast.makeText(act, "Registro limpio", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }
}
