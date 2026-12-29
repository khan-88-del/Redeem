package com.nexapad.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.nexapad.app.NexaApp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import top.niunaijun.blackbox.BlackBoxCore;

/**
 * Liquid Glass modal letting the user clone any installed app/game (including split APKs
 * like Free Fire MAX and BGMI) or import an APK file directly into BlackBoxCore.
 */
public final class AddGameDialog {
    public interface Listener {
        void onPickApkFile();
        void onCloneInstalled(String packageName, String label);
    }

    private static final class AppRow {
        final String pkg;
        final String label;
        final Drawable icon;
        final boolean isGame;
        final boolean alreadyCloned;
        final boolean isSplit;
        AppRow(String pkg, String label, Drawable icon, boolean isGame, boolean alreadyCloned, boolean isSplit) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
            this.isGame = isGame;
            this.alreadyCloned = alreadyCloned;
            this.isSplit = isSplit;
        }
    }

    private final Dialog dialog;
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    public AddGameDialog(Context ctx, Listener listener) {
        this.dialog = new Dialog(ctx);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        GlassCard root = new GlassCard(ctx);
        int pad = GlassTheme.dp(ctx, 18f);
        root.setPadding(pad, pad, pad, pad);
        root.setCornerRadiusDp(22f);
        root.setBorderAccent(GlassTheme.withAlpha(GlassTheme.CYAN, 0.45f));

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(GlassTheme.label(ctx, "CLONE INTO BLACKBOX SANDBOX", 14.5f, GlassTheme.TEXT_HIGH, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = GlassTheme.label(ctx, "✕", 14f, GlassTheme.TEXT_MED, true);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setFocusable(true);
        closeBtn.setClickable(true);
        closeBtn.setBackground(GlassTheme.focusablePill(ctx, 0x22FFFFFF,
                GlassTheme.withAlpha(GlassTheme.RUBY, 0.35f), 0x28FFFFFF, GlassTheme.RUBY, 10f));
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        int cbSize = GlassTheme.dp(ctx, 32f);
        header.addView(closeBtn, new LinearLayout.LayoutParams(cbSize, cbSize));
        root.addView(header);

        TextView sub = GlassTheme.label(ctx,
                "Installs via BlackBoxCore.installPackageAsUser(pkg, 0) with split APK support and isolated data / obb / media.",
                10.8f, GlassTheme.TEXT_LOW, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = GlassTheme.dp(ctx, 6f);
        subLp.bottomMargin = GlassTheme.dp(ctx, 12f);
        root.addView(sub, subLp);

        TextView pickFile = GlassTheme.label(ctx, "＋  Install APK File into Sandbox", 11.5f, 0xFF041018, true);
        pickFile.setGravity(Gravity.CENTER);
        pickFile.setFocusable(true);
        pickFile.setClickable(true);
        int pv = GlassTheme.dp(ctx, 11f), ph = GlassTheme.dp(ctx, 14f);
        pickFile.setPadding(ph, pv, ph, pv);
        pickFile.setBackground(GlassTheme.focusableGradientPill(
                ctx, GlassTheme.CYAN, GlassTheme.BLUE, Color.WHITE, 12f));
        pickFile.setOnClickListener(v -> {
            GlassTheme.haptic(v);
            dialog.dismiss();
            if (listener != null) listener.onPickApkFile();
        });
        root.addView(pickFile, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView lh = GlassTheme.label(ctx, "OR CLONE AN INSTALLED APP / GAME", 10f, GlassTheme.CYAN_SOFT, true);
        LinearLayout.LayoutParams lhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lhLp.topMargin = GlassTheme.dp(ctx, 14f);
        lhLp.bottomMargin = GlassTheme.dp(ctx, 8f);
        root.addView(lh, lhLp);

        ScrollView scroll = new ScrollView(ctx);
        LinearLayout listBox = new LinearLayout(ctx);
        listBox.setOrientation(LinearLayout.VERTICAL);

        ProgressBar pb = new ProgressBar(ctx);
        pb.getIndeterminateDrawable().setTint(GlassTheme.CYAN);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                GlassTheme.dp(ctx, 32f), GlassTheme.dp(ctx, 32f));
        pbLp.gravity = Gravity.CENTER_HORIZONTAL;
        pbLp.topMargin = GlassTheme.dp(ctx, 20f);
        pbLp.bottomMargin = GlassTheme.dp(ctx, 20f);
        listBox.addView(pb, pbLp);

        scroll.addView(listBox);
        int maxH = Math.min(GlassTheme.dp(ctx, 340f), ctx.getResources().getDisplayMetrics().heightPixels / 2);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int dw = Math.min(GlassTheme.dp(ctx, 560f), (int) (ctx.getResources().getDisplayMetrics().widthPixels * 0.92f));
            w.setLayout(dw, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.setOnDismissListener(d -> bg.shutdownNow());

        bg.execute(() -> {
            List<AppRow> rows = new ArrayList<>();
            PackageManager pm = ctx.getPackageManager();
            String selfPkg = ctx.getPackageName();
            try {
                List<ApplicationInfo> apps = pm.getInstalledApplications(0);
                for (ApplicationInfo ai : apps) {
                    if (ai == null || ai.packageName == null || ai.packageName.equals(selfPkg)) continue;
                    boolean isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                    if (isSystem && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0) continue;
                    if (pm.getLaunchIntentForPackage(ai.packageName) == null
                            && pm.getLeanbackLaunchIntentForPackage(ai.packageName) == null) continue;
                    String label = pm.getApplicationLabel(ai).toString();
                    String low = (label + " " + ai.packageName).toLowerCase(Locale.US);
                    boolean isGame = (ai.category == ApplicationInfo.CATEGORY_GAME)
                            || low.contains("freefire") || low.contains("free fire")
                            || low.contains("bgmi") || low.contains("pubg") || low.contains("codm");
                    boolean cloned = false;
                    try { cloned = BlackBoxCore.get().isInstalled(ai.packageName, NexaApp.DEFAULT_USER_ID); }
                    catch (Throwable ignored) {}
                    boolean isSplit = ai.splitSourceDirs != null && ai.splitSourceDirs.length > 0;
                    Drawable icon = null;
                    try { icon = pm.getApplicationIcon(ai); } catch (Throwable ignored) {}
                    rows.add(new AppRow(ai.packageName, label, icon, isGame, cloned, isSplit));
                }
            } catch (Throwable ignored) {}
            rows.sort(Comparator.comparing((AppRow r) -> !r.isGame)
                    .thenComparing(r -> r.label.toLowerCase(Locale.US)));

            main.post(() -> {
                listBox.removeAllViews();
                if (rows.isEmpty()) {
                    TextView empty = GlassTheme.label(ctx, "No user apps found — use Install APK File above.",
                            11.5f, GlassTheme.TEXT_LOW, false);
                    empty.setGravity(Gravity.CENTER);
                    empty.setPadding(0, GlassTheme.dp(ctx, 24f), 0, GlassTheme.dp(ctx, 24f));
                    listBox.addView(empty);
                    return;
                }
                for (AppRow row : rows) {
                    listBox.addView(buildRowView(ctx, row, () -> {
                        dialog.dismiss();
                        if (listener != null) listener.onCloneInstalled(row.pkg, row.label);
                    }));
                }
            });
        });
    }

    private View buildRowView(Context ctx, AppRow row, Runnable onClick) {
        LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.HORIZONTAL);
        ll.setGravity(Gravity.CENTER_VERTICAL);
        ll.setFocusable(true);
        ll.setClickable(true);
        int hp = GlassTheme.dp(ctx, 10f), vp = GlassTheme.dp(ctx, 8f);
        ll.setPadding(hp, vp, hp, vp);
        ll.setBackground(GlassTheme.focusablePill(ctx, 0x14FFFFFF,
                GlassTheme.withAlpha(GlassTheme.CYAN, 0.22f), 0x1EFFFFFF, GlassTheme.CYAN, 12f));
        ll.setOnClickListener(v -> { GlassTheme.haptic(v); onClick.run(); });

        ImageView iv = new ImageView(ctx);
        if (row.icon != null) iv.setImageDrawable(row.icon);
        int is = GlassTheme.dp(ctx, 36f);
        ll.addView(iv, new LinearLayout.LayoutParams(is, is));

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.leftMargin = GlassTheme.dp(ctx, 10f);
        String suffix = (row.isGame ? " • GAME" : "") + (row.isSplit ? " • SPLIT" : "");
        TextView name = GlassTheme.label(ctx, row.label + suffix, 12.5f, GlassTheme.TEXT_HIGH, true);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);
        TextView pkg = GlassTheme.label(ctx, row.pkg, 10f, GlassTheme.TEXT_LOW, false);
        pkg.setMaxLines(1);
        pkg.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(pkg);
        ll.addView(col, tLp);

        int pillColor = row.alreadyCloned ? GlassTheme.EMERALD_LIT : GlassTheme.CYAN;
        TextView pill = GlassTheme.label(ctx, row.alreadyCloned ? "CLONED" : "CLONE", 10f, pillColor, true);
        int ah = GlassTheme.dp(ctx, 10f), av = GlassTheme.dp(ctx, 5f);
        pill.setPadding(ah, av, ah, av);
        pill.setBackground(GlassTheme.roundRect(GlassTheme.withAlpha(pillColor, 0.14f),
                GlassTheme.withAlpha(pillColor, 0.45f), 1, GlassTheme.dpf(ctx, 99f)));
        ll.addView(pill);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = GlassTheme.dp(ctx, 6f);
        ll.setLayoutParams(lp);
        return ll;
    }

    public void show() {
        dialog.show();
    }
}
