package com.k70ace.tuner;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/** Indicador circular de bateria para la cabecera. */
final class RingView extends View {
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pctPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float pct = 0f;
    private String sub = "";

    RingView(Context context) {
        super(context);
        init(context);
    }

    RingView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context ctx) {
        float d = ctx.getResources().getDisplayMetrics().density;
        bgPaint.setStyle(Paint.Style.STROKE);
        bgPaint.setStrokeWidth(5f * d);
        bgPaint.setColor(0x33FFFFFF);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(5f * d);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setColor(0xFF34D399);
        pctPaint.setColor(Color.WHITE);
        pctPaint.setTextAlign(Paint.Align.CENTER);
        pctPaint.setTypeface(Typeface.DEFAULT_BOLD);
        pctPaint.setTextSize(16f * ctx.getResources().getDisplayMetrics().scaledDensity);
        subPaint.setColor(0xFFB7DDD0);
        subPaint.setTextAlign(Paint.Align.CENTER);
        subPaint.setTextSize(9f * ctx.getResources().getDisplayMetrics().scaledDensity);
    }

    void setData(float percent, String subtitle, int color) {
        this.pct = Math.max(0f, Math.min(100f, percent));
        this.sub = subtitle == null ? "" : subtitle;
        arcPaint.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        float pad = 4f * d;
        float size = Math.min(getWidth(), getHeight()) - pad * 2f;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        oval.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
        canvas.drawArc(oval, -90f, 360f, false, bgPaint);
        canvas.drawArc(oval, -90f, 360f * pct / 100f, false, arcPaint);

        float centerY = cy + pctPaint.getTextSize() * 0.32f;
        if (sub == null || sub.isEmpty()) {
            centerY = cy + pctPaint.getTextSize() * 0.34f;
        } else {
            centerY = cy - 1f * d;
        }
        canvas.drawText(Math.round(pct) + "%", cx, centerY, pctPaint);
        if (sub != null && !sub.isEmpty()) {
            canvas.drawText(sub, cx, cy + 13f * d, subPaint);
        }
    }
}
