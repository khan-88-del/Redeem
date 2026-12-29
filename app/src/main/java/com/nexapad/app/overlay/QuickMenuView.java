package com.nexapad.app.overlay;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.nexapad.app.ui.GlassCard;
import com.nexapad.app.ui.GlassTheme;

/**
 * Compact dark Liquid Glass floating quick menu opened from the Floating Circle Icon.
 * Contains:
 *   1. Tap (single touch node)
 *   2. 10x Tap (rapid burst tap node)
 *   3. Swipe (directional drag gesture node)
 *   4. Cursor / Camera Pan (with live Sensitivity slider)
 *   5. Lock / Edit Mode Toggle (+ macro reset delay selector & Clear/Exit actions)
 */
public final class QuickMenuView extends GlassCard {
    public interface Listener {
        void onAddTap();
        void onAddTap10x();
        void onAddSwipe();
        void onAddCamera();
        void onSensitivityChanged(float sensitivity);
        void onToggleLock();
        void onCycleMacroReset();
        void onClearAll();
        void onCloseMenu();
        void onExitGame();
    }

    private final TextView deviceBadge;
    private final TextView sensLabel;
    private final SeekBar sensSlider;
    private final TextView lockBtn;
    private final TextView resetChip;
    private final TextView exitBtn;
    private final Listener listener;

    public QuickMenuView(Context ctx, boolean inGameMode, Listener listener) {
        super(ctx);
        this.listener = listener;

        int pad = GlassTheme.dp(ctx, 12f);
        setPadding(pad, pad, pad, pad);
        setCornerRadiusDp(18f);
        setBorderAccent(GlassTheme.withAlpha(GlassTheme.CYAN, 0.42f));

        // Header
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = GlassTheme.label(ctx, "NEXAPAD MAPPER", 11.5f, GlassTheme.CYAN, true);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeX = GlassTheme.label(ctx, "✕", 12f, GlassTheme.TEXT_MED, true);
        closeX.setGravity(Gravity.CENTER);
        closeX.setFocusable(true);
        closeX.setClickable(true);
        closeX.setBackground(GlassTheme.focusablePill(ctx, 0x22FFFFFF, GlassTheme.withAlpha(GlassTheme.RUBY, 0.4f),
                0x28FFFFFF, GlassTheme.RUBY, 8f));
        closeX.setOnClickListener(v -> { GlassTheme.haptic(v); if (listener != null) listener.onCloseMenu(); });
        int xs = GlassTheme.dp(ctx, 26f);
        header.addView(closeX, new LinearLayout.LayoutParams(xs, xs));
        addView(header);

        // Input device auto-detect badge
        deviceBadge = GlassTheme.label(ctx, "● Detecting input...", 9.8f, GlassTheme.EMERALD_LIT, true);
        LinearLayout.LayoutParams dbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dbLp.topMargin = GlassTheme.dp(ctx, 6f);
        dbLp.bottomMargin = GlassTheme.dp(ctx, 8f);
        addView(deviceBadge, dbLp);

        // Row 1: Tap & 10x Tap
        LinearLayout row1 = new LinearLayout(ctx);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(actionBtn(ctx, "◎  Tap", GlassTheme.CYAN, () -> { if (listener != null) listener.onAddTap(); }),
                btnLp(ctx, 0, 4));
        row1.addView(actionBtn(ctx, "⚡ 10x Tap", GlassTheme.AMBER, () -> { if (listener != null) listener.onAddTap10x(); }),
                btnLp(ctx, 4, 0));
        addView(row1);

        // Row 2: Swipe & Camera Pan
        LinearLayout row2 = new LinearLayout(ctx);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = GlassTheme.dp(ctx, 6f);
        row2.addView(actionBtn(ctx, "➜  Swipe", GlassTheme.PURPLE, () -> { if (listener != null) listener.onAddSwipe(); }),
                btnLp(ctx, 0, 4));
        row2.addView(actionBtn(ctx, "⌖  Camera", GlassTheme.EMERALD_LIT, () -> { if (listener != null) listener.onAddCamera(); }),
                btnLp(ctx, 4, 0));
        addView(row2, r2Lp);

        // Camera Sensitivity slider
        LinearLayout sensRow = new LinearLayout(ctx);
        sensRow.setOrientation(LinearLayout.HORIZONTAL);
        sensRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = GlassTheme.dp(ctx, 10f);
        TextView sTitle = GlassTheme.label(ctx, "Camera Sensitivity", 10f, GlassTheme.TEXT_MED, true);
        sensRow.addView(sTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sensLabel = GlassTheme.label(ctx, "1.3x", 10.5f, GlassTheme.EMERALD_LIT, true);
        sensRow.addView(sensLabel);
        addView(sensRow, srLp);

        sensSlider = new SeekBar(ctx);
        sensSlider.setMax(38); // 0.2x .. 4.0x in 0.1x steps
        sensSlider.setProgress(11);
        sensSlider.setFocusable(true);
        sensSlider.getProgressDrawable().setTint(GlassTheme.EMERALD_LIT);
        sensSlider.getThumb().setTint(Color.WHITE);
        sensSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                float val = 0.2f + progress * 0.1f;
                sensLabel.setText(String.format(java.util.Locale.US, "%.1fx", val));
                if (fromUser && listener != null) listener.onSensitivityChanged(val);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        LinearLayout.LayoutParams slLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slLp.topMargin = GlassTheme.dp(ctx, 2f);
        addView(sensSlider, slLp);

        // Lock / Edit Mode Toggle (primary pill)
        lockBtn = GlassTheme.label(ctx, "🔓  EDIT MODE  •  Tap to LOCK", 10.8f, 0xFF041018, true);
        lockBtn.setGravity(Gravity.CENTER);
        lockBtn.setFocusable(true);
        lockBtn.setClickable(true);
        int lp = GlassTheme.dp(ctx, 9f);
        lockBtn.setPadding(lp, lp, lp, lp);
        lockBtn.setBackground(GlassTheme.focusableGradientPill(
                ctx, GlassTheme.CYAN, GlassTheme.BLUE, Color.WHITE, 12f));
        lockBtn.setOnClickListener(v -> {
            GlassTheme.haptic(v);
            if (listener != null) listener.onToggleLock();
        });
        LinearLayout.LayoutParams lockLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lockLp.topMargin = GlassTheme.dp(ctx, 8f);
        addView(lockBtn, lockLp);

        // Macro Reset & Clear / Exit row
        LinearLayout footer = new LinearLayout(ctx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = GlassTheme.dp(ctx, 8f);

        resetChip = GlassTheme.label(ctx, "5-Macro: 2.5s", 9.5f, GlassTheme.TEXT_MED, true);
        resetChip.setGravity(Gravity.CENTER);
        resetChip.setFocusable(true);
        resetChip.setClickable(true);
        int cp = GlassTheme.dp(ctx, 7f);
        resetChip.setPadding(cp, cp, cp, cp);
        resetChip.setBackground(GlassTheme.focusablePill(ctx, 0x1EFFFFFF, GlassTheme.withAlpha(GlassTheme.CYAN, 0.25f),
                0x30FFFFFF, GlassTheme.CYAN, 9f));
        resetChip.setOnClickListener(v -> { GlassTheme.haptic(v); if (listener != null) listener.onCycleMacroReset(); });
        footer.addView(resetChip, btnLp(ctx, 0, 4));

        TextView clearBtn = GlassTheme.label(ctx, "Clear", 9.5f, GlassTheme.RUBY, true);
        clearBtn.setGravity(Gravity.CENTER);
        clearBtn.setFocusable(true);
        clearBtn.setClickable(true);
        clearBtn.setPadding(cp, cp, cp, cp);
        clearBtn.setBackground(GlassTheme.focusablePill(ctx,
                GlassTheme.withAlpha(GlassTheme.RUBY, 0.14f), GlassTheme.withAlpha(GlassTheme.RUBY, 0.32f),
                GlassTheme.withAlpha(GlassTheme.RUBY, 0.45f), GlassTheme.RUBY, 9f));
        clearBtn.setOnClickListener(v -> { GlassTheme.haptic(v); if (listener != null) listener.onClearAll(); });
        footer.addView(clearBtn, btnLp(ctx, 2, inGameMode ? 4 : 0));

        exitBtn = GlassTheme.label(ctx, "Hide", 9.5f, GlassTheme.TEXT_HIGH, true);
        exitBtn.setGravity(Gravity.CENTER);
        exitBtn.setFocusable(true);
        exitBtn.setClickable(true);
        exitBtn.setPadding(cp, cp, cp, cp);
        exitBtn.setBackground(GlassTheme.focusablePill(ctx, 0x26FFFFFF, GlassTheme.withAlpha(GlassTheme.PURPLE, 0.35f),
                0x35FFFFFF, GlassTheme.PURPLE, 9f));
        exitBtn.setOnClickListener(v -> { GlassTheme.haptic(v); if (listener != null) listener.onExitGame(); });
        exitBtn.setVisibility(inGameMode ? View.VISIBLE : View.GONE);
        if (inGameMode) footer.addView(exitBtn, btnLp(ctx, 2, 0));

        addView(footer, fLp);
    }

    public void updateDeviceBadge(String text, boolean hasMouse) {
        deviceBadge.setText((hasMouse ? "🖱  " : "●  ") + text);
        deviceBadge.setTextColor(hasMouse ? GlassTheme.EMERALD_LIT : GlassTheme.CYAN_SOFT);
    }

    public void setSensitivity(float sens) {
        int progress = Math.max(0, Math.min(38, Math.round((sens - 0.2f) * 10f)));
        sensSlider.setProgress(progress);
        sensLabel.setText(String.format(java.util.Locale.US, "%.1fx", sens));
    }

    public void setLocked(boolean locked) {
        if (locked) {
            lockBtn.setText("🔒  LOCKED  •  Tap to EDIT");
            lockBtn.setTextColor(0xFF041410);
            lockBtn.setBackground(GlassTheme.focusableGradientPill(
                    getContext(), GlassTheme.EMERALD_LIT, GlassTheme.CYAN, Color.WHITE, 12f));
        } else {
            lockBtn.setText("🔓  EDIT MODE  •  Tap to LOCK");
            lockBtn.setTextColor(0xFF041018);
            lockBtn.setBackground(GlassTheme.focusableGradientPill(
                    getContext(), GlassTheme.CYAN, GlassTheme.BLUE, Color.WHITE, 12f));
        }
    }

    public void setMacroResetMs(long ms) {
        if (ms <= 0L) resetChip.setText("5-Macro: Cycle");
        else resetChip.setText(String.format(java.util.Locale.US, "5-Macro: %.1fs", ms / 1000f));
    }

    private TextView actionBtn(Context ctx, String text, int accent, Runnable action) {
        TextView tv = GlassTheme.label(ctx, text, 10.5f, GlassTheme.TEXT_HIGH, true);
        tv.setGravity(Gravity.CENTER);
        tv.setFocusable(true);
        tv.setClickable(true);
        int pv = GlassTheme.dp(ctx, 9f);
        int ph = GlassTheme.dp(ctx, 6f);
        tv.setPadding(ph, pv, ph, pv);
        tv.setBackground(GlassTheme.focusablePill(
                ctx,
                GlassTheme.withAlpha(accent, 0.16f),
                GlassTheme.withAlpha(accent, 0.36f),
                GlassTheme.withAlpha(accent, 0.55f),
                Color.WHITE,
                10f));
        tv.setOnClickListener(v -> {
            GlassTheme.haptic(v);
            action.run();
        });
        return tv;
    }

    private static LinearLayout.LayoutParams btnLp(Context ctx, int leftDp, int rightDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = GlassTheme.dp(ctx, leftDp);
        lp.rightMargin = GlassTheme.dp(ctx, rightDp);
        return lp;
    }
}
