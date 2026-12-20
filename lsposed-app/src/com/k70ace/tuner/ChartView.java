package com.k70ace.tuner;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** Grafico de lineas/area para las metricas en tiempo real. */
final class ChartView extends View {
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line2Paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot2Paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private final Path line2Path = new Path();

    private float[] data1 = new float[0];
    private float[] data2 = new float[0];
    private int color1 = 0xFF10B981;
    private int color2 = 0xFF3B82F6;
    private int gridColor = 0x22000000;
    private int emptyTextColor = 0xFF8FA3B8;
    private float fixedMin = Float.NaN;
    private float fixedMax = Float.NaN;
    private boolean hasSecond = false;
    private String emptyText = "Recopilando datos...";

    ChartView(Context context) {
        super(context);
        float d = context.getResources().getDisplayMetrics().density;
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.4f * d);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setColor(color1);

        fillPaint.setStyle(Paint.Style.FILL);

        line2Paint.setStyle(Paint.Style.STROKE);
        line2Paint.setStrokeWidth(1.8f * d);
        line2Paint.setStrokeCap(Paint.Cap.ROUND);
        line2Paint.setColor(color2);
        line2Paint.setPathEffect(new DashPathEffect(new float[] { 4f * d, 3f * d }, 0f));

        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(color1);
        dot2Paint.setStyle(Paint.Style.FILL);
        dot2Paint.setColor(color2);

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(Math.max(1f, d));

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(11f * context.getResources().getDisplayMetrics().scaledDensity);
    }

    void setColors(int first, int second) {
        color1 = first;
        color2 = second;
        linePaint.setColor(first);
        line2Paint.setColor(second);
        dotPaint.setColor(first);
        dot2Paint.setColor(second);
        hasSecond = true;
        invalidate();
    }

    void setGridColor(int color, int textColor) {
        gridColor = color;
        emptyTextColor = textColor;
        invalidate();
    }

    void setFixedRange(float min, float max) {
        fixedMin = min;
        fixedMax = max;
        invalidate();
    }

    void setData(float[] values) {
        data1 = values == null ? new float[0] : values;
        hasSecond = false;
        data2 = new float[0];
        invalidate();
    }

    void setTwoSeries(float[] first, float[] second, int c1, int c2) {
        data1 = first == null ? new float[0] : first;
        data2 = second == null ? new float[0] : second;
        color1 = c1;
        color2 = c2;
        linePaint.setColor(c1);
        line2Paint.setColor(c2);
        dotPaint.setColor(c1);
        dot2Paint.setColor(c2);
        hasSecond = true;
        invalidate();
    }

    void setEmptyText(String text) {
        emptyText = text;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 4 || h <= 4) return;

        float d = getResources().getDisplayMetrics().density;
        gridPaint.setColor(gridColor);
        float top = 6f * d;
        float bottom = h - 6f * d;
        float left = 2f * d;
        float right = w - 2f * d;

        // Rejilla horizontal
        for (int i = 0; i < 4; i++) {
            float y = top + (bottom - top) * i / 3f;
            canvas.drawLine(left, y, right, y, gridPaint);
        }

        int n = Math.min(data1.length, 240);
        if (n == 0 || (n == 1 && data1[0] < 0)) {
            textPaint.setColor(emptyTextColor);
            float baseline = h / 2f - (textPaint.ascent() + textPaint.descent()) / 2f;
            canvas.drawText(emptyText, w / 2f, baseline, textPaint);
            return;
        }

        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        int start = Math.max(0, data1.length - n);
        for (int i = start; i < data1.length; i++) {
            float v = data1[i];
            if (v < 0) continue;
            if (v < min) min = v;
            if (v > max) max = v;
        }
        if (hasSecond) {
            int n2 = Math.min(data2.length, 240);
            int s2 = Math.max(0, data2.length - n2);
            for (int i = s2; i < data2.length; i++) {
                float v = data2[i];
                if (v < 0) continue;
                if (v < min) min = v;
                if (v > max) max = v;
            }
        }
        if (min == Float.MAX_VALUE) {
            textPaint.setColor(emptyTextColor);
            float baseline = h / 2f - (textPaint.ascent() + textPaint.descent()) / 2f;
            canvas.drawText(emptyText, w / 2f, baseline, textPaint);
            return;
        }

        if (!Float.isNaN(fixedMin) && !Float.isNaN(fixedMax)) {
            min = fixedMin;
            max = fixedMax;
        } else {
            if (!hasSecond || max > 0) min = Math.min(min, 0f);
            float span = Math.max(0.001f, max - min);
            max = max + span * 0.12f;
            if (max <= 0f) max = 1f;
            if (min < 0f) min = 0f;
            if (max - min < 0.001f) max = min + 1f;
        }
        float range = Math.max(0.001f, max - min);

        buildPath(data1, start, data1.length, left, right, top, bottom, min, range, linePath, n);
        linePaint.setColor(color1);
        canvas.drawPath(linePath, linePaint);

        // Relleno degradado bajo la primera serie
        fillPath.set(linePath);
        fillPath.lineTo(right, bottom);
        fillPath.lineTo(left, bottom);
        fillPath.close();
        fillPaint.setShader(new LinearGradient(0f, top, 0f, bottom,
                Ui.alpha(color1, 95), Ui.alpha(color1, 2), Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, fillPaint);

        if (hasSecond && data2.length > 0) {
            int n2 = Math.min(data2.length, 240);
            int s2 = data2.length - n2;
            buildPath(data2, s2, data2.length, left, right, top, bottom, min, range, line2Path, n2);
            line2Paint.setColor(color2);
            canvas.drawPath(line2Path, line2Paint);
        }

        // Ultimo punto
        int lastIndex = data1.length - 1;
        if (data1[lastIndex] >= 0) {
            float x = xFor(n - 1, n, left, right);
            float y = yFor(data1[lastIndex], top, bottom, min, range);
            canvas.drawCircle(x, y, 4.2f * d, dot2Paint == dotPaint ? dotPaint : dotPaint);
            dotPaint.setColor(0xFFFFFFFF);
            canvas.drawCircle(x, y, 2.4f * d, dotPaint);
            dotPaint.setColor(color1);
        }
        if (hasSecond && data2.length > 0 && data2[data2.length - 1] >= 0) {
            int n2 = Math.min(data2.length, 240);
            float x2 = xFor(n2 - 1, n2, left, right);
            float y2 = yFor(data2[data2.length - 1], top, bottom, min, range);
            canvas.drawCircle(x2, y2, 3.4f * d, dot2Paint);
        }
    }

    private void buildPath(float[] arr, int start, int end, float left, float right,
                           float top, float bottom, float min, float range,
                           Path path, int count) {
        path.reset();
        boolean started = false;
        float prevX = 0f;
        float prevY = 0f;
        int total = count;
        for (int i = start; i < end; i++) {
            float v = arr[i];
            if (v < 0) v = min;
            int idx = i - start;
            float x = xFor(idx, total, left, right);
            float y = yFor(v, top, bottom, min, range);
            if (!started) {
                path.moveTo(x, y);
                started = true;
            } else {
                float midX = (prevX + x) / 2f;
                float midY = (prevY + y) / 2f;
                path.quadTo(prevX, prevY, midX, midY);
                if (idx == total - 1) {
                    path.lineTo(x, y);
                }
            }
            prevX = x;
            prevY = y;
        }
    }

    private float xFor(int idx, int count, float left, float right) {
        if (count <= 1) return right;
        return left + (right - left) * idx / (float) (count - 1);
    }

    private float yFor(float value, float top, float bottom, float min, float range) {
        float r = (value - min) / range;
        if (r < 0f) r = 0f;
        if (r > 1f) r = 1f;
        return bottom - r * (bottom - top);
    }
}
