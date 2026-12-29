package com.nexapad.app.overlay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

import com.nexapad.app.ui.GlassTheme;

/**
 * Draggable Liquid Glass floating circle icon (Octopus-style orb) with glowing ring and crosshair emblem.
 */
public final class FloatingIconView extends View {
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean expanded = false;
    private boolean locked = false;
    private boolean focusedState = false;

    public FloatingIconView(Context ctx) {
        super(ctx);
        setFocusable(true);
        setClickable(true);
        ringPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setColor(0xFFF8FAFC);
        setOnFocusChangeListener((v, hasFocus) -> {
            focusedState = hasFocus;
            animate().scaleX(hasFocus ? 1.12f : 1f).scaleY(hasFocus ? 1.12f : 1f).setDuration(110).start();
            invalidate();
        });
    }

    public void setExpanded(boolean expanded) {
        this.expanded = expanded;
        invalidate();
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
        setAlpha(locked ? 0.62f : 0.96f);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float cx = w * 0.5f, cy = h * 0.5f;
        float r = Math.min(w, h) * 0.5f;
        glowPaint.setShader(new RadialGradient(
                cx, cy, r,
                new int[]{0x5500E5FF, 0x206366F1, 0x00000000},
                new float[]{0.35f, 0.72f, 1f},
                Shader.TileMode.CLAMP));
        fillPaint.setShader(new LinearGradient(
                0, 0, w, h,
                new int[]{0xEB102242, 0xEB070F22},
                null, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float cx = w * 0.5f, cy = h * 0.5f;
        float coreR = Math.min(w, h) * 0.39f;

        canvas.drawCircle(cx, cy, Math.min(w, h) * 0.49f, glowPaint);
        canvas.drawCircle(cx, cy, coreR, fillPaint);

        int c1 = expanded ? GlassTheme.PURPLE : (locked ? GlassTheme.EMERALD_LIT : GlassTheme.CYAN);
        int c2 = expanded ? GlassTheme.CYAN : (locked ? GlassTheme.CYAN : GlassTheme.PURPLE);
        ringPaint.setStrokeWidth(GlassTheme.dpf(getContext(), focusedState ? 3.2f : 2.3f));
        ringPaint.setShader(new LinearGradient(cx - coreR, cy - coreR, cx + coreR, cy + coreR, c1, c2, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, coreR, ringPaint);

        // Specular top sheen dot
        Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        sheen.setColor(GlassTheme.withAlpha(Color.WHITE, 0.28f));
        canvas.drawCircle(cx - coreR * 0.28f, cy - coreR * 0.32f, coreR * 0.16f, sheen);

        // Virtual mapper emblem (crosshair '+' when normal, lock glyph when locked, 'X' when menu open)
        float arm = coreR * 0.42f;
        iconPaint.setStrokeWidth(GlassTheme.dpf(getContext(), 2.4f));
        if (expanded) {
            float d = arm * 0.72f;
            canvas.drawLine(cx - d, cy - d, cx + d, cy + d, iconPaint);
            canvas.drawLine(cx + d, cy - d, cx - d, cy + d, iconPaint);
        } else if (locked) {
            float bw = coreR * 0.48f, bh = coreR * 0.40f;
            iconPaint.setColor(GlassTheme.EMERALD_LIT);
            canvas.drawArc(cx - bw * 0.55f, cy - bh * 1.1f, cx + bw * 0.55f, cy - bh * 0.05f, 180, 180, false, iconPaint);
            Paint box = new Paint(Paint.ANTI_ALIAS_FLAG);
            box.setColor(GlassTheme.EMERALD_LIT);
            canvas.drawRoundRect(cx - bw * 0.72f, cy - bh * 0.2f, cx + bw * 0.72f, cy + bh * 0.9f,
                    GlassTheme.dpf(getContext(), 3f), GlassTheme.dpf(getContext(), 3f), box);
            iconPaint.setColor(0xFFF8FAFC);
        } else {
            canvas.drawLine(cx - arm, cy, cx + arm, cy, iconPaint);
            canvas.drawLine(cx, cy - arm, cx, cy + arm, iconPaint);
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(GlassTheme.CYAN);
            canvas.drawCircle(cx, cy, coreR * 0.16f, dot);
        }
    }
}
