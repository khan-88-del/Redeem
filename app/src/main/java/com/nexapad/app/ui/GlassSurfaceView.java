package com.nexapad.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/**
 * Ultra-lightweight Dark Liquid Glass backdrop.
 * Uses pre-built shaders and low-overhead drawing (zero heavy blur passes) for smooth 60fps on 32-inch Acer TVs.
 */
public final class GlassSurfaceView extends View {
    private final Paint basePaint = new Paint();
    private final Paint orb1Paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orb2Paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orb3Paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int w, h;

    public GlassSurfaceView(Context ctx) {
        super(ctx);
        setWillNotDraw(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        this.w = w;
        this.h = h;
        if (w <= 0 || h <= 0) return;

        basePaint.setShader(new LinearGradient(
                0, 0, w * 0.65f, h,
                new int[]{0xFF040712, 0xFF070D20, 0xFF050814},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));

        float r1 = Math.max(w, h) * 0.52f;
        orb1Paint.setShader(new RadialGradient(
                w * 0.14f, h * 0.12f, r1,
                new int[]{0x3800E5FF, 0x143B82F6, 0x00000000},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));

        float r2 = Math.max(w, h) * 0.48f;
        orb2Paint.setShader(new RadialGradient(
                w * 0.88f, h * 0.24f, r2,
                new int[]{0x30A855F7, 0x126366F1, 0x00000000},
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP));

        float r3 = Math.max(w, h) * 0.42f;
        orb3Paint.setShader(new RadialGradient(
                w * 0.52f, h * 0.96f, r3,
                new int[]{0x2210B981, 0x0C00E5FF, 0x00000000},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (w <= 0 || h <= 0) return;
        canvas.drawRect(0, 0, w, h, basePaint);
        canvas.drawRect(0, 0, w, h, orb1Paint);
        canvas.drawRect(0, 0, w, h, orb2Paint);
        canvas.drawRect(0, 0, w, h, orb3Paint);
    }
}
