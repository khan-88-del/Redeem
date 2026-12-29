package com.nexapad.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.widget.LinearLayout;

/**
 * Translucent dark Liquid Glass container with crisp specular top sheen and subtle border.
 */
public class GlassCard extends LinearLayout {
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float radiusPx;
    private int accentColor = 0x38FFFFFF;
    private boolean focusedHighlight = false;

    public GlassCard(Context ctx) {
        super(ctx);
        setOrientation(VERTICAL);
        setWillNotDraw(false);
        this.radiusPx = GlassTheme.dpf(ctx, 20f);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Math.max(1f, GlassTheme.dpf(ctx, 1f)));
    }

    public void setCornerRadiusDp(float dp) {
        this.radiusPx = GlassTheme.dpf(getContext(), dp);
        invalidate();
    }

    public void setBorderAccent(int color) {
        this.accentColor = color;
        invalidate();
    }

    public void setFocusedHighlight(boolean on) {
        this.focusedHighlight = on;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float inset = borderPaint.getStrokeWidth() * 0.5f;
        rect.set(inset, inset, w - inset, h - inset);
        if (w > 0 && h > 0) {
            fillPaint.setShader(new LinearGradient(
                    0, 0, 0, h,
                    new int[]{0xC9142038, 0xB80A1224},
                    null, Shader.TileMode.CLAMP));
            sheenPaint.setShader(new LinearGradient(
                    0, 0, 0, h * 0.45f,
                    new int[]{0x22FFFFFF, 0x00FFFFFF},
                    null, Shader.TileMode.CLAMP));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawRoundRect(rect, radiusPx, radiusPx, fillPaint);
        canvas.drawRoundRect(rect, radiusPx, radiusPx, sheenPaint);
        borderPaint.setColor(focusedHighlight ? GlassTheme.CYAN : accentColor);
        borderPaint.setStrokeWidth(GlassTheme.dpf(getContext(), focusedHighlight ? 2.2f : 1f));
        canvas.drawRoundRect(rect, radiusPx, radiusPx, borderPaint);
        super.onDraw(canvas);
    }
}
