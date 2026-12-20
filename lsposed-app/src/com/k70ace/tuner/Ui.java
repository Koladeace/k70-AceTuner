package com.k70ace.tuner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Utilidades visuales: paleta clara/oscura, tarjetas, botones, chips y textos. */
final class Ui {
    static final int STYLE_PRIMARY = 0;
    static final int STYLE_SECONDARY = 1;
    static final int STYLE_DANGER = 2;
    static final int STYLE_GHOST = 3;

    static final class Palette {
        int bg, surface, surfaceAlt, outline, text, textMuted;
        int accent, accentDark, onAccent, primaryBg, primaryText;
        int headerStart, headerEnd, headerText, headerMuted, headerChipBg, headerChipText;
        int chipBg, chipText, chipMutedBg, chipMutedText;
        int green, blue, orange, purple, pink, red, cyan;
        int logBg, logText, logMuted, inputBg;
        int dangerBg, dangerText;

        static Palette light() {
            Palette p = new Palette();
            p.bg = 0xFFF1F5F3;
            p.surface = 0xFFFFFFFF;
            p.surfaceAlt = 0xFFF4F7F6;
            p.outline = 0xFFE2E8E5;
            p.text = 0xFF0F1F1A;
            p.textMuted = 0xFF64748B;
            p.accent = 0xFF10B981;
            p.accentDark = 0xFF0B7A55;
            p.onAccent = 0xFFFFFFFF;
            p.primaryBg = 0xFF0B7A55;
            p.primaryText = 0xFFFFFFFF;
            p.headerStart = 0xFF082E23;
            p.headerEnd = 0xFF0E6B58;
            p.headerText = 0xFFFFFFFF;
            p.headerMuted = 0xFFB7DDD0;
            p.headerChipBg = 0x33FFFFFF;
            p.headerChipText = 0xFFFFFFFF;
            p.chipBg = 0xFFE3F5ED;
            p.chipText = 0xFF047857;
            p.chipMutedBg = 0xFFE8EDEA;
            p.chipMutedText = 0xFF64748B;
            p.green = 0xFF10B981;
            p.blue = 0xFF3B82F6;
            p.orange = 0xFFF59E0B;
            p.purple = 0xFF8B5CF6;
            p.pink = 0xFFEC4899;
            p.red = 0xFFEF4444;
            p.cyan = 0xFF06B6D4;
            p.logBg = 0xFF0B1220;
            p.logText = 0xFFD1FAE5;
            p.logMuted = 0xFF7C8DA6;
            p.inputBg = 0xFFF4F7F6;
            p.dangerBg = 0xFFFEE2E2;
            p.dangerText = 0xFFB91C1C;
            return p;
        }

        static Palette dark() {
            Palette p = new Palette();
            p.bg = 0xFF0A1018;
            p.surface = 0xFF121B2A;
            p.surfaceAlt = 0xFF182435;
            p.outline = 0xFF223247;
            p.text = 0xFFE5EDF5;
            p.textMuted = 0xFF8FA3B8;
            p.accent = 0xFF34D399;
            p.accentDark = 0xFF10B981;
            p.onAccent = 0xFF04231A;
            p.primaryBg = 0xFF34D399;
            p.primaryText = 0xFF04231A;
            p.headerStart = 0xFF051C16;
            p.headerEnd = 0xFF0E5A49;
            p.headerText = 0xFFF0FDF9;
            p.headerMuted = 0xFF9FD8C7;
            p.headerChipBg = 0x2EFFFFFF;
            p.headerChipText = 0xFFF0FDF9;
            p.chipBg = 0xFF11382C;
            p.chipText = 0xFF86EFAC;
            p.chipMutedBg = 0xFF1B293A;
            p.chipMutedText = 0xFF9FB2C7;
            p.green = 0xFF34D399;
            p.blue = 0xFF60A5FA;
            p.orange = 0xFFFBBF24;
            p.purple = 0xFFA78BFA;
            p.pink = 0xFFF472B6;
            p.red = 0xFFF87171;
            p.cyan = 0xFF22D3EE;
            p.logBg = 0xFF060B12;
            p.logText = 0xFFD1FAE5;
            p.logMuted = 0xFF6E8299;
            p.inputBg = 0xFF0F1724;
            p.dangerBg = 0xFF3B1418;
            p.dangerText = 0xFFFCA5A5;
            return p;
        }
    }

    final Context ctx;
    final Palette p;
    final float density;

    Ui(Context ctx) {
        this.ctx = ctx;
        this.p = PaletteFor(ctx);
        this.density = ctx.getResources().getDisplayMetrics().density;
    }

    private static Palette PaletteFor(Context ctx) {
        int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES ? Palette.dark() : Palette.light();
    }

    int dp(float v) {
        return Math.round(v * density);
    }

    Drawable rounded(int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    Drawable roundedStroke(int fill, float radiusDp, int strokeColor) {
        return roundedStroke(fill, radiusDp, strokeColor, 1f);
    }

    Drawable roundedStroke(int fill, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        return g;
    }

    Drawable ripple(int fill, float radiusDp) {
        GradientDrawable content = new GradientDrawable();
        content.setColor(fill);
        content.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, null);
    }

    Drawable rippleStroke(int fill, float radiusDp, int strokeColor) {
        GradientDrawable content = new GradientDrawable();
        content.setColor(fill);
        content.setCornerRadius(dp(radiusDp));
        content.setStroke(Math.max(1, dp(1)), strokeColor);
        return new RippleDrawable(ColorStateList.valueOf(0x22000000), content, null);
    }

    Drawable headerGradient() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] { p.headerStart, p.headerEnd });
        float r = dp(28);
        g.setCornerRadii(new float[] { 0, 0, 0, 0, r, r, r, r });
        return g;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    TextView text(String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setLineSpacing(dp(2), 1.0f);
        return tv;
    }

    TextView title(String s) {
        return text(s, 16, p.text, true);
    }

    TextView muted(String s, float sp) {
        return text(s, sp, p.textMuted, false);
    }

    TextView sectionTitle(String s) {
        TextView tv = text(s, 13, p.textMuted, true);
        tv.setLetterSpacing(0.04f);
        tv.setAllCaps(true);
        return tv;
    }

    LinearLayout card(LinearLayout parent, String title, String subtitle) {
        LinearLayout card = cardView(title, subtitle);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        parent.addView(card, lp);
        return card;
    }

    LinearLayout cardView(String title, String subtitle) {
        LinearLayout card = column();
        int pad = dp(16);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(roundedStroke(p.surface, 18, p.outline, 1));
        card.setElevation(dp(1));
        if (title != null) {
            TextView t = title(title);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            card.addView(t);
        }
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = muted(subtitle, 12);
            s.setPadding(0, dp(3), 0, dp(8));
            card.addView(s);
        }
        return card;
    }

    Button button(String label, int style) {
        Button b = new Button(ctx);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setMinHeight(dp(44));
        b.setMinimumHeight(dp(44));
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        b.setStateListAnimator(null);
        if (style == STYLE_PRIMARY) {
            b.setBackground(ripple(p.primaryBg, 14));
            b.setTextColor(p.primaryText);
        } else if (style == STYLE_DANGER) {
            b.setBackground(ripple(p.dangerBg, 14));
            b.setTextColor(p.dangerText);
        } else if (style == STYLE_GHOST) {
            b.setBackground(ripple(0x00000000, 14));
            b.setTextColor(p.accentDark);
        } else {
            b.setBackground(rippleStroke(p.surfaceAlt, 14, p.outline));
            b.setTextColor(p.text);
        }
        return b;
    }

    TextView chip(String label, int bg, int fg) {
        TextView tv = text(label, 11, fg, true);
        tv.setPadding(dp(10), dp(5), dp(10), dp(5));
        tv.setBackground(rounded(bg, 20));
        return tv;
    }

    TextView headerChip(String label) {
        TextView tv = text(label, 11, p.headerChipText, true);
        tv.setPadding(dp(10), dp(5), dp(10), dp(5));
        tv.setBackground(rounded(p.headerChipBg, 20));
        return tv;
    }

    EditText input(String hint) {
        EditText e = new EditText(ctx);
        e.setHint(hint);
        e.setHintTextColor(p.textMuted);
        e.setTextColor(p.text);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        e.setBackground(roundedStroke(p.inputBg, 12, p.outline));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setMinHeight(dp(44));
        return e;
    }

    View divider() {
        View v = new View(ctx);
        v.setBackgroundColor(p.outline);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(10);
        v.setLayoutParams(lp);
        return v;
    }

    LinearLayout.LayoutParams lpMatchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    LinearLayout.LayoutParams lpWrapWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    LinearLayout.LayoutParams lpWeight(float weight) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
    }

    LinearLayout.LayoutParams lpWeightHeight(float weight, int height) {
        return new LinearLayout.LayoutParams(0, height, weight);
    }

    LinearLayout.LayoutParams lpMatchHeight(int height) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
    }

    void margins(View v, int l, int t, int r, int b) {
        ViewGroup.LayoutParams raw = v.getLayoutParams();
        if (raw instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
            lp.setMargins(dp(l), dp(t), dp(r), dp(b));
            v.setLayoutParams(lp);
        }
    }

    static int alpha(int color, int a) {
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }
}
