package com.nexapad.app.ui;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.nexapad.app.NexaApp;
import com.nexapad.app.R;

import java.io.File;

import top.niunaijun.blackbox.core.env.BEnvironment;

/**
 * Liquid Glass grid card for a real BlackBoxCore-installed virtualized game.
 */
public final class GameCardView extends GlassCard {
    public interface Callbacks {
        void onPlay(ApplicationInfo appInfo, String label);
        void onOptions(ApplicationInfo appInfo, String label);
    }

    public GameCardView(Context ctx, ApplicationInfo appInfo, Callbacks cb) {
        super(ctx);
        PackageManager pm = ctx.getPackageManager();
        String pkg = appInfo.packageName;
        String label = resolveLabel(pm, appInfo);

        int pad = GlassTheme.dp(ctx, 14f);
        setPadding(pad, pad, pad, pad);
        setCornerRadiusDp(18f);
        setBorderAccent(GlassTheme.withAlpha(GlassTheme.CYAN, 0.22f));

        // Top row: real app icon + title/badges + options button
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        int iconSize = GlassTheme.dp(ctx, 54f);
        ImageView iconView = new ImageView(ctx);
        iconView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iconView.setBackground(GlassTheme.roundRect(0xFF0E1B33, GlassTheme.withAlpha(Color.WHITE, 0.14f),
                Math.max(1, GlassTheme.dp(ctx, 1f)), GlassTheme.dpf(ctx, 14f)));
        iconView.setClipToOutline(true);
        iconView.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        Drawable icon = null;
        try { icon = pm.getApplicationIcon(pkg); } catch (Throwable ignored) {}
        if (icon == null) {
            try { icon = appInfo.loadIcon(pm); } catch (Throwable ignored) {}
        }
        if (icon != null) {
            iconView.setImageDrawable(icon);
        } else {
            iconView.setImageResource(R.mipmap.ic_launcher_fg);
            int ip = GlassTheme.dp(ctx, 4f);
            iconView.setPadding(ip, ip, ip, ip);
        }
        top.addView(iconView, new LinearLayout.LayoutParams(iconSize, iconSize));

        LinearLayout meta = new LinearLayout(ctx);
        meta.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        metaLp.leftMargin = GlassTheme.dp(ctx, 12f);
        metaLp.rightMargin = GlassTheme.dp(ctx, 6f);

        TextView title = GlassTheme.label(ctx, label, 14.5f, GlassTheme.TEXT_HIGH, true);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        meta.addView(title);

        TextView pkgTv = GlassTheme.label(ctx, pkg, 10.5f, GlassTheme.TEXT_LOW, false);
        pkgTv.setMaxLines(1);
        pkgTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams pkgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pkgLp.topMargin = GlassTheme.dp(ctx, 2f);
        meta.addView(pkgTv, pkgLp);

        LinearLayout badges = new LinearLayout(ctx);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = GlassTheme.dp(ctx, 6f);

        String mode = detectStorageMode(pkg);
        int storageColor = "OBB".equals(mode) ? GlassTheme.PURPLE
                : ("BOTH".equals(mode) ? GlassTheme.AMBER : GlassTheme.CYAN);
        badges.addView(makeChip(ctx, mode, storageColor));

        boolean hasData = hasFiles(BEnvironment.getDataDir(pkg, NexaApp.DEFAULT_USER_ID));
        TextView guestChip = makeChip(ctx, hasData ? "GUEST SAVED" : "SANDBOXED", GlassTheme.EMERALD_LIT);
        LinearLayout.LayoutParams gcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gcLp.leftMargin = GlassTheme.dp(ctx, 6f);
        badges.addView(guestChip, gcLp);

        meta.addView(badges, brLp);
        top.addView(meta, metaLp);

        TextView moreBtn = GlassTheme.label(ctx, "⋮", 18f, GlassTheme.TEXT_MED, true);
        moreBtn.setGravity(Gravity.CENTER);
        moreBtn.setFocusable(true);
        moreBtn.setClickable(true);
        int mbSize = GlassTheme.dp(ctx, 34f);
        moreBtn.setBackground(GlassTheme.focusablePill(ctx,
                0x22FFFFFF, GlassTheme.withAlpha(GlassTheme.CYAN, 0.25f),
                0x28FFFFFF, GlassTheme.CYAN, 12f));
        moreBtn.setOnClickListener(v -> {
            GlassTheme.haptic(v);
            if (cb != null) cb.onOptions(appInfo, label);
        });
        moreBtn.setOnFocusChangeListener((v, hasFocus) -> setFocusedHighlight(hasFocus));
        top.addView(moreBtn, new LinearLayout.LayoutParams(mbSize, mbSize));
        addView(top);

        // Bottom row: engine tag + PLAY button
        LinearLayout bottom = new LinearLayout(ctx);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams botLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        botLp.topMargin = GlassTheme.dp(ctx, 12f);

        String tag = (appInfo.splitSourceDirs != null && appInfo.splitSourceDirs.length > 0)
                ? "BLACKBOX • SPLIT APK" : "BLACKBOX • USER 0";
        bottom.addView(GlassTheme.label(ctx, tag, 10f, GlassTheme.TEXT_LOW, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView playBtn = GlassTheme.label(ctx, "▶  PLAY", 12.5f, 0xFF041018, true);
        playBtn.setGravity(Gravity.CENTER);
        playBtn.setFocusable(true);
        playBtn.setClickable(true);
        int ph = GlassTheme.dp(ctx, 18f), pv = GlassTheme.dp(ctx, 9f);
        playBtn.setPadding(ph, pv, ph, pv);
        playBtn.setBackground(GlassTheme.focusableGradientPill(
                ctx, GlassTheme.CYAN, 0xFF38BDF8, Color.WHITE, 99f));
        playBtn.setOnClickListener(v -> {
            GlassTheme.haptic(v);
            if (cb != null) cb.onPlay(appInfo, label);
        });
        playBtn.setOnFocusChangeListener((v, hasFocus) -> {
            setFocusedHighlight(hasFocus);
            playBtn.animate().scaleX(hasFocus ? 1.06f : 1f).scaleY(hasFocus ? 1.06f : 1f).setDuration(120).start();
        });
        bottom.addView(playBtn);
        addView(bottom, botLp);
    }

    public static String detectStorageMode(String pkg) {
        int u = NexaApp.DEFAULT_USER_ID;
        boolean hasObb = hasFiles(BEnvironment.getExternalObbDir(pkg, u));
        boolean hasData = hasFiles(BEnvironment.getExternalDataDir(pkg, u));
        String low = pkg == null ? "" : pkg.toLowerCase(java.util.Locale.US);
        if (low.contains("freefire")) return hasObb ? "BOTH" : "DATA";
        if (low.contains("pubg") || low.contains("bgmi") || low.contains("codm")) return hasData ? "BOTH" : "OBB";
        if (hasObb && hasData) return "BOTH";
        if (hasObb) return "OBB";
        return "DATA";
    }

    private static String resolveLabel(PackageManager pm, ApplicationInfo ai) {
        try {
            ApplicationInfo host = pm.getApplicationInfo(ai.packageName, 0);
            CharSequence l = pm.getApplicationLabel(host);
            if (l != null && l.length() > 0) return l.toString();
        } catch (Throwable ignored) {}
        try {
            CharSequence l = ai.loadLabel(pm);
            if (l != null && l.length() > 0) return l.toString();
        } catch (Throwable ignored) {}
        return ai.packageName;
    }

    private static boolean hasFiles(File dir) {
        if (dir == null || !dir.isDirectory()) return false;
        File[] list = dir.listFiles();
        if (list == null) return false;
        for (File f : list) {
            if (f.isFile() && f.length() > 0) return true;
            if (f.isDirectory() && hasFiles(f)) return true;
        }
        return false;
    }

    private static TextView makeChip(Context ctx, String text, int color) {
        TextView tv = GlassTheme.label(ctx, text, 9f, color, true);
        int hp = GlassTheme.dp(ctx, 6f), vp = GlassTheme.dp(ctx, 2.5f);
        tv.setPadding(hp, vp, hp, vp);
        tv.setBackground(GlassTheme.roundRect(
                GlassTheme.withAlpha(color, 0.16f),
                GlassTheme.withAlpha(color, 0.45f),
                Math.max(1, GlassTheme.dp(ctx, 0.8f)),
                GlassTheme.dpf(ctx, 6f)));
        return tv;
    }
}
