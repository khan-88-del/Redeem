package com.nexapad.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.TextView;

public final class GlassTheme {
    // Deep ambient obsidian base
    public static final int BG_DEEP     = 0xFF04060E;
    public static final int BG_MID      = 0xFF080E1F;
    public static final int BG_CARD     = 0xB80E172E;
    public static final int BG_GLASS_HI = 0x26FFFFFF;

    // Liquid neon accents
    public static final int CYAN        = 0xFF00E5FF;
    public static final int CYAN_SOFT   = 0xFF67E8F9;
    public static final int BLUE        = 0xFF3B82F6;
    public static final int INDIGO      = 0xFF6366F1;
    public static final int PURPLE      = 0xFFA855F7;
    public static final int EMERALD     = 0xFF10B981;
    public static final int EMERALD_LIT = 0xFF34D399;
    public static final int AMBER       = 0xFFF59E0B;
    public static final int RUBY        = 0xFFF43F5E;

    // Text hierarchy
    public static final int TEXT_HIGH   = 0xFFF8FAFC;
    public static final int TEXT_MED    = 0xCCCBD5E1;
    public static final int TEXT_LOW    = 0x8F94A3B8;

    private GlassTheme() {}

    public static int dp(Context ctx, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    public static float dpf(Context ctx, float dp) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics());
    }

    public static int withAlpha(int color, float alpha01) {
        int a = Math.max(0, Math.min(255, Math.round(alpha01 * 255f)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public static GradientDrawable roundRect(int fill, int stroke, int strokePx, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(radiusPx);
        gd.setColor(fill);
        if (strokePx > 0) gd.setStroke(strokePx, stroke);
        return gd;
    }

    public static GradientDrawable gradientRect(int c1, int c2, int stroke, int strokePx, float radiusPx) {
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0) gd.setStroke(strokePx, stroke);
        return gd;
    }

    public static GradientDrawable circle(int fill, int stroke, int strokePx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(fill);
        if (strokePx > 0) gd.setStroke(strokePx, stroke);
        return gd;
    }

    /** Creates a TV D-Pad + touch-friendly Liquid Glass button background with crisp focus glow. */
    public static android.graphics.drawable.Drawable focusablePill(
            Context ctx, int fill, int fillFocused, int stroke, int strokeFocused, float radiusDp) {
        float r = dpf(ctx, radiusDp);
        int sw = Math.max(1, dp(ctx, 1f));
        int swF = Math.max(2, dp(ctx, 2f));

        GradientDrawable normal = roundRect(fill, stroke, sw, r);
        GradientDrawable focused = roundRect(fillFocused, strokeFocused, swF, r);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{android.R.attr.state_pressed}, focused);
        states.addState(new int[]{}, normal);

        return new RippleDrawable(ColorStateList.valueOf(withAlpha(CYAN, 0.28f)), states, normal);
    }

    public static android.graphics.drawable.Drawable focusableGradientPill(
            Context ctx, int c1, int c2, int strokeFocused, float radiusDp) {
        float r = dpf(ctx, radiusDp);
        GradientDrawable normal = gradientRect(c1, c2, withAlpha(Color.WHITE, 0.26f), Math.max(1, dp(ctx, 1f)), r);
        GradientDrawable focused = gradientRect(c1, c2, strokeFocused, Math.max(2, dp(ctx, 2.5f)), r);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{android.R.attr.state_pressed}, focused);
        states.addState(new int[]{}, normal);

        return new RippleDrawable(ColorStateList.valueOf(withAlpha(Color.WHITE, 0.24f)), states, normal);
    }

    public static TextView label(Context ctx, String text, float sp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif",
                bold ? Typeface.BOLD : Typeface.NORMAL));
        tv.setIncludeFontPadding(false);
        return tv;
    }

    public static void haptic(View v) {
        if (v == null) return;
        try {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Throwable ignored) {}
    }

    public static boolean isTvDevice(Context ctx) {
        android.app.UiModeManager ui = (android.app.UiModeManager) ctx.getSystemService(Context.UI_MODE_SERVICE);
        if (ui != null && ui.getCurrentModeType() == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION) {
            return true;
        }
        return !ctx.getPackageManager().hasSystemFeature("android.hardware.touchscreen");
    }
}
