package com.nexapad.app.overlay;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

import com.nexapad.app.model.KeyNode;
import com.nexapad.app.ui.GlassTheme;

/**
 * Circular virtual touch mapping node:
 *  - Shows color-coded Liquid Glass ring (TAP=cyan, 10x=amber, SWIPE=purple, CAM=emerald)
 *  - Top-right 'x' delete badge (visible in Edit mode, hidden in Locked mode)
 *  - Bottom-left sequence badge (1..5) when up to 5 nodes share the exact same key
 *  - Blinks/pulses cleanly while listening for a key press from TV remote / air mouse / keyboard / gamepad
 *  - Expanding trigger flash when activated in Locked gameplay mode
 */
public final class KeyNodeView extends View {
    public final KeyNode node;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pulsePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint closeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint closeXPain = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean listening = false;
    private boolean locked = false;
    private int sequenceBadge = 0; // 0 = standalone, 1..5 = shared key macro index
    private float blinkPhase = 0f;
    private float flashAlpha = 0f;
    private float cameraSensitivity = 1.25f;
    private ValueAnimator blinkAnim;
    private ValueAnimator flashAnim;

    public KeyNodeView(Context ctx, KeyNode node) {
        super(ctx);
        this.node = node;
        ringPaint.setStyle(Paint.Style.STROKE);
        pulsePaint.setStyle(Paint.Style.STROKE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        subPaint.setTextAlign(Paint.Align.CENTER);
        subPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        closeXPain.setColor(Color.WHITE);
        closeXPain.setStrokeCap(Paint.Cap.ROUND);
        closeXPain.setStyle(Paint.Style.STROKE);
        setWillNotDraw(false);
    }

    public int accentColor() {
        switch (node.type) {
            case KeyNode.TYPE_TAP_10X: return GlassTheme.AMBER;
            case KeyNode.TYPE_SWIPE: return GlassTheme.PURPLE;
            case KeyNode.TYPE_CAMERA: return GlassTheme.EMERALD_LIT;
            default: return GlassTheme.CYAN;
        }
    }

    public int desiredSizePx() {
        return GlassTheme.dp(getContext(), node.type == KeyNode.TYPE_CAMERA ? 94f : 68f);
    }

    public float closeButtonCenterX() {
        float d = GlassTheme.dpf(getContext(), 11f);
        return getWidth() - d;
    }

    public float closeButtonCenterY() {
        return GlassTheme.dpf(getContext(), 11f);
    }

    public boolean hitCloseButton(float localX, float localY) {
        if (locked) return false;
        float r = GlassTheme.dpf(getContext(), 17f);
        float dx = localX - closeButtonCenterX();
        float dy = localY - closeButtonCenterY();
        return (dx * dx + dy * dy) <= (r * r);
    }

    public void setListening(boolean on) {
        if (this.listening == on) return;
        this.listening = on;
        if (on) {
            blinkAnim = ValueAnimator.ofFloat(0f, 1f);
            blinkAnim.setDuration(520L);
            blinkAnim.setRepeatMode(ValueAnimator.REVERSE);
            blinkAnim.setRepeatCount(ValueAnimator.INFINITE);
            blinkAnim.setInterpolator(new AccelerateDecelerateInterpolator());
            blinkAnim.addUpdateListener(a -> {
                blinkPhase = (float) a.getAnimatedValue();
                invalidate();
            });
            blinkAnim.start();
        } else {
            if (blinkAnim != null) {
                blinkAnim.cancel();
                blinkAnim = null;
            }
            blinkPhase = 0f;
            invalidate();
        }
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
        if (locked) setListening(false);
        setAlpha(locked ? 0.42f : 1.0f);
        invalidate();
    }

    public void setSequenceBadge(int idx1to5) {
        if (this.sequenceBadge != idx1to5) {
            this.sequenceBadge = idx1to5;
            invalidate();
        }
    }

    public void setCameraSensitivity(float sens) {
        this.cameraSensitivity = sens;
        invalidate();
    }

    public void triggerFlash() {
        if (flashAnim != null) flashAnim.cancel();
        setAlpha(locked ? 0.96f : 1.0f);
        flashAnim = ValueAnimator.ofFloat(1f, 0f);
        flashAnim.setDuration(280L);
        flashAnim.addUpdateListener(a -> {
            flashAlpha = (float) a.getAnimatedValue();
            if (locked) setAlpha(0.42f + flashAlpha * 0.54f);
            invalidate();
        });
        flashAnim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (blinkAnim != null) blinkAnim.cancel();
        if (flashAnim != null) flashAnim.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float cx = w * 0.5f, cy = h * 0.5f;
        float d = getResources().getDisplayMetrics().density;
        float coreR = (node.type == KeyNode.TYPE_CAMERA ? 38f : 24.5f) * d;
        int accent = accentColor();

        // Trigger flash halo or blinking listening ring
        if (flashAlpha > 0.01f) {
            pulsePaint.setColor(GlassTheme.withAlpha(accent, flashAlpha * 0.85f));
            pulsePaint.setStrokeWidth(3f * d);
            canvas.drawCircle(cx, cy, coreR + (1f - flashAlpha) * 14f * d, pulsePaint);
        }
        if (listening) {
            pulsePaint.setColor(GlassTheme.withAlpha(Color.WHITE, 0.35f + blinkPhase * 0.65f));
            pulsePaint.setStrokeWidth((2.4f + blinkPhase * 2.2f) * d);
            canvas.drawCircle(cx, cy, coreR + (3f + blinkPhase * 6f) * d, pulsePaint);
        }

        // Translucent dark circle fill
        int baseFill = listening
                ? GlassTheme.withAlpha(accent, 0.25f + blinkPhase * 0.32f)
                : (flashAlpha > 0.05f ? GlassTheme.withAlpha(accent, 0.30f + flashAlpha * 0.32f) : 0xB8081224);
        fillPaint.setColor(baseFill);
        canvas.drawCircle(cx, cy, coreR, fillPaint);

        // Ring border
        ringPaint.setColor(listening ? Color.WHITE : accent);
        ringPaint.setStrokeWidth((listening ? 2.8f : 2.1f) * d);
        canvas.drawCircle(cx, cy, coreR, ringPaint);

        // Camera crosshair reticle
        if (node.type == KeyNode.TYPE_CAMERA) {
            Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);
            cross.setColor(GlassTheme.withAlpha(accent, 0.55f));
            cross.setStrokeWidth(1.2f * d);
            canvas.drawLine(cx - coreR * 0.72f, cy, cx + coreR * 0.72f, cy, cross);
            canvas.drawLine(cx, cy - coreR * 0.72f, cx, cy + coreR * 0.72f, cross);
        }

        // Primary label inside circle
        String mainLabel;
        if (node.type == KeyNode.TYPE_CAMERA) {
            mainLabel = "CAM";
        } else if (listening) {
            mainLabel = "KEY?";
        } else if (node.isBound()) {
            mainLabel = node.keyLabel != null && !node.keyLabel.isEmpty() ? node.keyLabel : "?";
        } else {
            mainLabel = "+";
        }

        textPaint.setColor(listening ? Color.WHITE : GlassTheme.TEXT_HIGH);
        textPaint.setTextSize((mainLabel.length() >= 4 ? 10.5f : (mainLabel.equals("+") ? 18f : 12.5f)) * d);
        float textY = cy - ((textPaint.descent() + textPaint.ascent()) * 0.5f)
                - (node.type == KeyNode.TYPE_CAMERA || (!listening && node.type != KeyNode.TYPE_TAP) ? 3.5f * d : 0f);
        canvas.drawText(mainLabel, cx, textY, textPaint);

        // Type / sensitivity sub-label
        if (node.type == KeyNode.TYPE_CAMERA) {
            subPaint.setColor(GlassTheme.EMERALD_LIT);
            subPaint.setTextSize(8.5f * d);
            canvas.drawText(String.format(java.util.Locale.US, "%.1fx", cameraSensitivity), cx, cy + 15f * d, subPaint);
        } else if (!listening && node.type != KeyNode.TYPE_TAP) {
            subPaint.setColor(accent);
            subPaint.setTextSize(7.8f * d);
            canvas.drawText(node.typeShort(), cx, cy + 12f * d, subPaint);
        }

        // Bottom-left sequential same-key macro badge (1..5)
        if (sequenceBadge > 0) {
            float bx = 12f * d;
            float by = h - 12f * d;
            float br = 9.5f * d;
            badgeBgPaint.setColor(accent);
            canvas.drawCircle(bx, by, br, badgeBgPaint);
            subPaint.setColor(0xFF040A14);
            subPaint.setTextSize(10f * d);
            float byText = by - ((subPaint.descent() + subPaint.ascent()) * 0.5f);
            canvas.drawText(String.valueOf(sequenceBadge), bx, byText, subPaint);
        }

        // Top-right 'x' close/delete button (Edit mode only!)
        if (!locked) {
            float xx = closeButtonCenterX();
            float xy = closeButtonCenterY();
            float xr = 10.5f * d;
            closeBgPaint.setColor(GlassTheme.RUBY);
            canvas.drawCircle(xx, xy, xr, closeBgPaint);
            closeXPain.setStrokeWidth(1.9f * d);
            float arm = 3.8f * d;
            canvas.drawLine(xx - arm, xy - arm, xx + arm, xy + arm, closeXPain);
            canvas.drawLine(xx + arm, xy - arm, xx - arm, xy + arm, closeXPain);
        }
    }
}
