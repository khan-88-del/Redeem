package com.nexapad.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.nexapad.app.NexaApp;
import com.nexapad.app.core.PrefsStore;
import com.nexapad.app.core.RamCleaner;
import com.nexapad.app.model.GameProfile;

import java.io.File;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.env.BEnvironment;

/**
 * Real BlackBoxCore BEnvironment inspector & management sheet for a cloned game.
 */
public final class GameOptionsSheet {
    public interface Listener {
        void onPlay(ApplicationInfo appInfo, String label);
        void onChanged();
    }

    public static void show(Context ctx, ApplicationInfo appInfo, String label, PrefsStore prefs, Listener listener) {
        int userId = NexaApp.DEFAULT_USER_ID;
        String pkg = appInfo.packageName;

        Dialog d = new Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        GlassCard root = new GlassCard(ctx);
        int pad = GlassTheme.dp(ctx, 18f);
        root.setPadding(pad, pad, pad, pad);
        root.setCornerRadiusDp(20f);
        root.setBorderAccent(GlassTheme.withAlpha(GlassTheme.PURPLE, 0.45f));

        root.addView(GlassTheme.label(ctx, label, 15f, GlassTheme.TEXT_HIGH, true));
        TextView sub = GlassTheme.label(ctx, pkg + "  •  User " + userId + "  •  " + GameCardView.detectStorageMode(pkg),
                10.5f, GlassTheme.CYAN_SOFT, true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = GlassTheme.dp(ctx, 3f);
        slp.bottomMargin = GlassTheme.dp(ctx, 12f);
        root.addView(sub, slp);

        File dataDir = BEnvironment.getDataDir(pkg, userId);
        File extDataDir = BEnvironment.getExternalDataDir(pkg, userId);
        File extObbDir = BEnvironment.getExternalObbDir(pkg, userId);
        File extMediaDir = new File(BEnvironment.getExternalUserDir(userId), "Android/media/" + pkg);

        LinearLayout paths = new LinearLayout(ctx);
        paths.setOrientation(LinearLayout.VERTICAL);
        int pp = GlassTheme.dp(ctx, 10f);
        paths.setPadding(pp, pp, pp, pp);
        paths.setBackground(GlassTheme.roundRect(0x66060D1D, 0x2AFFFFFF, 1, GlassTheme.dpf(ctx, 12f)));
        paths.addView(GlassTheme.label(ctx, "BLACKBOX ISOLATED STORAGE", 9.5f, GlassTheme.EMERALD_LIT, true));
        paths.addView(pathRow(ctx, "Guest data/user/0", RamCleaner.formatMb(dirSize(dataDir))));
        paths.addView(pathRow(ctx, "Android/data/" + pkg, RamCleaner.formatMb(dirSize(extDataDir))));
        paths.addView(pathRow(ctx, "Android/obb/" + pkg, RamCleaner.formatMb(dirSize(extObbDir))));
        paths.addView(pathRow(ctx, "Android/media/" + pkg, RamCleaner.formatMb(dirSize(extMediaDir))));
        root.addView(paths);

        addBtn(ctx, root, "▶  Launch via BlackBoxCore", GlassTheme.CYAN, () -> {
            d.dismiss();
            if (listener != null) listener.onPlay(appInfo, label);
        });

        addBtn(ctx, root, "⏹  Force Stop Virtual Instance", GlassTheme.INDIGO, () -> {
            try {
                BlackBoxCore.get().stopPackage(pkg, userId);
                Toast.makeText(ctx, label + " stopped", Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
                Toast.makeText(ctx, "Stop failed: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        addBtn(ctx, root, "🧹  Clear Cache (Keep Guest ID)", GlassTheme.AMBER, () -> {
            long freed = clearCacheOnly(pkg, userId);
            Toast.makeText(ctx, "Cleared " + RamCleaner.formatMb(freed) + " cache — Guest data preserved",
                    Toast.LENGTH_SHORT).show();
        });

        addBtn(ctx, root, "↺  Reset Keymap Profile", GlassTheme.PURPLE, () -> {
            prefs.saveProfile(new GameProfile(pkg));
            Toast.makeText(ctx, "Keymap nodes reset for " + label, Toast.LENGTH_SHORT).show();
        });

        addBtn(ctx, root, "🗑  Uninstall Clone", GlassTheme.RUBY, () -> {
            try {
                BlackBoxCore.get().uninstallPackageAsUser(pkg, userId);
                prefs.removeProfile(pkg);
                d.dismiss();
                if (listener != null) listener.onChanged();
                Toast.makeText(ctx, "Removed " + label, Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
                Toast.makeText(ctx, "Uninstall failed: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        TextView close = GlassTheme.label(ctx, "CLOSE", 11.5f, GlassTheme.TEXT_MED, true);
        close.setGravity(Gravity.CENTER);
        close.setFocusable(true);
        close.setClickable(true);
        int cp = GlassTheme.dp(ctx, 9f);
        close.setPadding(cp, cp, cp, cp);
        close.setBackground(GlassTheme.focusablePill(ctx, 0x1AFFFFFF, 0x33FFFFFF, 0x26FFFFFF, Color.WHITE, 10f));
        close.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = GlassTheme.dp(ctx, 10f);
        root.addView(close, clp);

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int dw = Math.min(GlassTheme.dp(ctx, 480f), (int) (ctx.getResources().getDisplayMetrics().widthPixels * 0.90f));
            w.setLayout(dw, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        d.show();
    }

    private static long clearCacheOnly(String pkg, int userId) {
        File c1 = BEnvironment.getDataCacheDir(pkg, userId);
        File c2 = BEnvironment.getExternalDataCacheDir(pkg, userId);
        long freed = dirSize(c1) + dirSize(c2);
        deleteChildren(c1);
        deleteChildren(c2);
        return freed;
    }

    private static void deleteChildren(File dir) {
        if (dir == null || !dir.isDirectory()) return;
        File[] kids = dir.listFiles();
        if (kids == null) return;
        for (File k : kids) {
            if (k.isDirectory()) deleteChildren(k);
            k.delete();
        }
    }

    private static long dirSize(File f) {
        if (f == null || !f.exists()) return 0L;
        if (f.isFile()) return f.length();
        File[] kids = f.listFiles();
        if (kids == null) return 0L;
        long total = 0L;
        for (File k : kids) total += dirSize(k);
        return total;
    }

    private static LinearLayout pathRow(Context ctx, String label, String size) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = GlassTheme.dp(ctx, 5f);
        r.setLayoutParams(lp);
        r.addView(GlassTheme.label(ctx, label, 9.8f, GlassTheme.TEXT_MED, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(GlassTheme.label(ctx, size, 9.8f, GlassTheme.CYAN_SOFT, true));
        return r;
    }

    private static void addBtn(Context ctx, LinearLayout parent, String text, int accent, Runnable action) {
        TextView b = GlassTheme.label(ctx, text, 11.5f, GlassTheme.TEXT_HIGH, true);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setFocusable(true);
        b.setClickable(true);
        int hp = GlassTheme.dp(ctx, 14f), vp = GlassTheme.dp(ctx, 10f);
        b.setPadding(hp, vp, hp, vp);
        b.setBackground(GlassTheme.focusablePill(ctx, GlassTheme.withAlpha(accent, 0.14f),
                GlassTheme.withAlpha(accent, 0.30f), GlassTheme.withAlpha(accent, 0.45f), Color.WHITE, 11f));
        b.setOnClickListener(v -> { GlassTheme.haptic(v); action.run(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = GlassTheme.dp(ctx, 8f);
        parent.addView(b, lp);
    }
}
