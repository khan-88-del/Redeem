package com.nexapad.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.nexapad.app.core.InputDeviceWatcher;
import com.nexapad.app.core.PrefsStore;
import com.nexapad.app.core.RamCleaner;
import com.nexapad.app.overlay.OverlayService;
import com.nexapad.app.ui.AddGameDialog;
import com.nexapad.app.ui.GameCardView;
import com.nexapad.app.ui.GameOptionsSheet;
import com.nexapad.app.ui.GlassCard;
import com.nexapad.app.ui.GlassSurfaceView;
import com.nexapad.app.ui.GlassTheme;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.env.BEnvironment;
import top.niunaijun.blackbox.entity.pm.InstallResult;

/**
 * NEXAPAD Home Screen powered exclusively by the real BlackBoxCore virtualization engine.
 * Zero mock screens, zero placeholder views, zero host-app fallback launching.
 */
public final class MainActivity extends Activity {
    private static final int REQ_PICK_APK = 2041;
    private static final int REQ_OVERLAY_PERM = 2042;
    private static final int REQ_ALL_FILES = 2043;

    private PrefsStore prefs;
    private InputDeviceWatcher deviceWatcher;
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private TextView ramValueTv, ramSubTv, cleanRamBtn, devicePillTv, overlayToggleBtn, busyTextTv;
    private ProgressBar ramBar;
    private GlassCard overlayBanner;
    private LinearLayout gridContainer;
    private FrameLayout busyOverlay;
    private boolean cleaning = false;
    private boolean storagePromptAttempted = false;
    private String pendingLaunchPkg = null;
    private String pendingLaunchLabel = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = NexaApp.get().getPrefs();
        deviceWatcher = new InputDeviceWatcher(this);

        if (Build.VERSION.SDK_INT >= 30) {
            try { getWindow().setDecorFitsSystemWindows(false); } catch (Throwable ignored) {}
        }

        buildUi();
        refreshRam();
        refreshClonedGames();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.addView(new GlassSurfaceView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int hPad = GlassTheme.dp(this, GlassTheme.isTvDevice(this) ? 28f : 16f);
        int baseTop = GlassTheme.dp(this, 24f);
        int baseBottom = GlassTheme.dp(this, 36f);
        content.setPadding(hPad, baseTop, hPad, baseBottom);
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets sys = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars()
                                | android.view.WindowInsets.Type.displayCutout());
                content.setPadding(
                        hPad + sys.left,
                        Math.max(baseTop, sys.top + GlassTheme.dp(this, 10f)),
                        hPad + sys.right,
                        baseBottom + sys.bottom);
                return insets;
            });
        }
        scroll.addView(content);
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout brandCol = new LinearLayout(this);
        brandCol.setOrientation(LinearLayout.VERTICAL);
        TextView brand = GlassTheme.label(this, "NEXAPAD", 22f, GlassTheme.TEXT_HIGH, true);
        brand.setLetterSpacing(0.08f);
        brandCol.addView(brand);
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
                ? Build.SUPPORTED_ABIS[0].toUpperCase(Locale.US) : "ARM";
        brandCol.addView(GlassTheme.label(this, "BLACKBOX SANDBOX & KEYMAPPER  •  " + abi,
                9.5f, GlassTheme.CYAN_SOFT, true));
        header.addView(brandCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        devicePillTv = GlassTheme.label(this, "● Ready", 10f, GlassTheme.EMERALD_LIT, true);
        devicePillTv.setPadding(GlassTheme.dp(this, 10f), GlassTheme.dp(this, 5f),
                GlassTheme.dp(this, 10f), GlassTheme.dp(this, 5f));
        devicePillTv.setBackground(GlassTheme.roundRect(
                GlassTheme.withAlpha(GlassTheme.EMERALD, 0.14f),
                GlassTheme.withAlpha(GlassTheme.EMERALD_LIT, 0.42f), 1, GlassTheme.dpf(this, 99f)));
        header.addView(devicePillTv);
        content.addView(header);

        // SYSTEM_ALERT_WINDOW permission banner
        overlayBanner = new GlassCard(this);
        int bp = GlassTheme.dp(this, 14f);
        overlayBanner.setPadding(bp, bp, bp, bp);
        overlayBanner.setCornerRadiusDp(16f);
        overlayBanner.setBorderAccent(GlassTheme.withAlpha(GlassTheme.AMBER, 0.55f));
        LinearLayout obRow = new LinearLayout(this);
        obRow.setOrientation(LinearLayout.HORIZONTAL);
        obRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout obText = new LinearLayout(this);
        obText.setOrientation(LinearLayout.VERTICAL);
        obText.addView(GlassTheme.label(this, "Display Over Other Apps Required", 12.5f, GlassTheme.TEXT_HIGH, true));
        obText.addView(GlassTheme.label(this, "Grant SYSTEM_ALERT_WINDOW for the persistent floating keymapper orb.",
                10.5f, GlassTheme.TEXT_MED, false));
        obRow.addView(obText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView grantBtn = GlassTheme.label(this, "GRANT", 11f, 0xFF140C02, true);
        grantBtn.setFocusable(true);
        grantBtn.setClickable(true);
        grantBtn.setPadding(GlassTheme.dp(this, 16f), GlassTheme.dp(this, 9f),
                GlassTheme.dp(this, 16f), GlassTheme.dp(this, 9f));
        grantBtn.setBackground(GlassTheme.focusableGradientPill(
                this, GlassTheme.AMBER, 0xFFFDE047, Color.WHITE, 99f));
        grantBtn.setOnClickListener(v -> { GlassTheme.haptic(v); requestOverlayPermission(); });
        LinearLayout.LayoutParams gbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gbLp.leftMargin = GlassTheme.dp(this, 10f);
        obRow.addView(grantBtn, gbLp);
        overlayBanner.addView(obRow);
        LinearLayout.LayoutParams obLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        obLp.topMargin = GlassTheme.dp(this, 14f);
        content.addView(overlayBanner, obLp);

        // RAM Cleaner & Primary Controls Card
        GlassCard ctrl = new GlassCard(this);
        int cp = GlassTheme.dp(this, 16f);
        ctrl.setPadding(cp, cp, cp, cp);
        ctrl.setCornerRadiusDp(20f);
        ctrl.setBorderAccent(GlassTheme.withAlpha(GlassTheme.CYAN, 0.28f));

        LinearLayout ramTop = new LinearLayout(this);
        ramTop.setOrientation(LinearLayout.HORIZONTAL);
        ramTop.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout ramInfo = new LinearLayout(this);
        ramInfo.setOrientation(LinearLayout.VERTICAL);
        ramInfo.addView(GlassTheme.label(this, "SYSTEM MEMORY", 9.5f, GlassTheme.CYAN_SOFT, true));
        ramValueTv = GlassTheme.label(this, "Scanning RAM...", 18f, GlassTheme.TEXT_HIGH, true);
        ramInfo.addView(ramValueTv);
        ramSubTv = GlassTheme.label(this, "Protects NEXAPAD, overlay & active game", 10.5f, GlassTheme.TEXT_LOW, false);
        ramInfo.addView(ramSubTv);
        ramTop.addView(ramInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        cleanRamBtn = GlassTheme.label(this, "🧹  Clean Background RAM", 11.5f, 0xFF041410, true);
        cleanRamBtn.setGravity(Gravity.CENTER);
        cleanRamBtn.setFocusable(true);
        cleanRamBtn.setClickable(true);
        cleanRamBtn.setPadding(GlassTheme.dp(this, 16f), GlassTheme.dp(this, 11f),
                GlassTheme.dp(this, 16f), GlassTheme.dp(this, 11f));
        cleanRamBtn.setBackground(GlassTheme.focusableGradientPill(
                this, GlassTheme.EMERALD_LIT, GlassTheme.CYAN, Color.WHITE, 99f));
        cleanRamBtn.setOnClickListener(v -> { GlassTheme.haptic(v); runCleanRam(); });
        ramTop.addView(cleanRamBtn);
        ctrl.addView(ramTop);

        ramBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        ramBar.setMax(100);
        ramBar.getProgressDrawable().setTint(GlassTheme.CYAN);
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, GlassTheme.dp(this, 7f));
        rbLp.topMargin = GlassTheme.dp(this, 10f);
        rbLp.bottomMargin = GlassTheme.dp(this, 14f);
        ctrl.addView(ramBar, rbLp);

        LinearLayout actRow = new LinearLayout(this);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        int apv = GlassTheme.dp(this, 12f), aph = GlassTheme.dp(this, 14f);

        TextView addBtn = GlassTheme.label(this, "＋  ADD GAME (+)", 12.5f, 0xFF041018, true);
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setFocusable(true);
        addBtn.setClickable(true);
        addBtn.setPadding(aph, apv, aph, apv);
        addBtn.setBackground(GlassTheme.focusableGradientPill(
                this, GlassTheme.CYAN, GlassTheme.INDIGO, Color.WHITE, 14f));
        addBtn.setOnClickListener(v -> { GlassTheme.haptic(v); openAddGameDialog(); });
        LinearLayout.LayoutParams agLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.45f);
        agLp.rightMargin = GlassTheme.dp(this, 10f);
        actRow.addView(addBtn, agLp);

        overlayToggleBtn = GlassTheme.label(this, "◉  Orb ON", 11.5f, GlassTheme.TEXT_HIGH, true);
        overlayToggleBtn.setGravity(Gravity.CENTER);
        overlayToggleBtn.setFocusable(true);
        overlayToggleBtn.setClickable(true);
        overlayToggleBtn.setPadding(aph, apv, aph, apv);
        overlayToggleBtn.setBackground(GlassTheme.focusablePill(this,
                GlassTheme.withAlpha(GlassTheme.PURPLE, 0.22f),
                GlassTheme.withAlpha(GlassTheme.PURPLE, 0.42f),
                GlassTheme.withAlpha(GlassTheme.PURPLE, 0.55f), Color.WHITE, 14f));
        overlayToggleBtn.setOnClickListener(v -> { GlassTheme.haptic(v); toggleOverlay(); });
        actRow.addView(overlayToggleBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ctrl.addView(actRow);

        LinearLayout.LayoutParams ccLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ccLp.topMargin = GlassTheme.dp(this, 16f);
        content.addView(ctrl, ccLp);

        LinearLayout gh = new LinearLayout(this);
        gh.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ghLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ghLp.topMargin = GlassTheme.dp(this, 20f);
        ghLp.bottomMargin = GlassTheme.dp(this, 10f);
        gh.addView(GlassTheme.label(this, "CLONED GAMES (BLACKBOX USER 0)", 11f, GlassTheme.TEXT_MED, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        gh.addView(GlassTheme.label(this, "Isolated data / obb / media", 10f, GlassTheme.TEXT_LOW, false));
        content.addView(gh, ghLp);

        gridContainer = new LinearLayout(this);
        gridContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(gridContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        busyOverlay = new FrameLayout(this);
        busyOverlay.setBackgroundColor(0xB8030610);
        busyOverlay.setClickable(true);
        busyOverlay.setVisibility(View.GONE);
        GlassCard busyCard = new GlassCard(this);
        busyCard.setPadding(GlassTheme.dp(this, 24f), GlassTheme.dp(this, 20f),
                GlassTheme.dp(this, 24f), GlassTheme.dp(this, 20f));
        busyCard.setCornerRadiusDp(20f);
        busyCard.setGravity(Gravity.CENTER_HORIZONTAL);
        ProgressBar sp = new ProgressBar(this);
        sp.getIndeterminateDrawable().setTint(GlassTheme.CYAN);
        busyCard.addView(sp, new LinearLayout.LayoutParams(GlassTheme.dp(this, 36f), GlassTheme.dp(this, 36f)));
        busyTextTv = GlassTheme.label(this, "Installing in BlackBoxCore...", 12.5f, GlassTheme.TEXT_HIGH, true);
        LinearLayout.LayoutParams btLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btLp.topMargin = GlassTheme.dp(this, 12f);
        busyCard.addView(busyTextTv, btLp);
        FrameLayout.LayoutParams bcl = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bcl.gravity = Gravity.CENTER;
        busyOverlay.addView(busyCard, bcl);
        root.addView(busyOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
    }

    private void refreshClonedGames() {
        bg.execute(() -> {
            List<ApplicationInfo> cloned = new ArrayList<>();
            try {
                List<ApplicationInfo> raw = BlackBoxCore.get().getInstalledApplications(0, NexaApp.DEFAULT_USER_ID);
                if (raw != null) cloned.addAll(raw);
            } catch (Throwable ignored) {}
            cloned.sort(Comparator.comparing(a -> a.packageName.toLowerCase(Locale.US)));

            main.post(() -> renderGrid(cloned));
        });
    }

    private void renderGrid(List<ApplicationInfo> games) {
        gridContainer.removeAllViews();
        if (games.isEmpty()) {
            GlassCard empty = new GlassCard(this);
            int ep = GlassTheme.dp(this, 24f);
            empty.setPadding(ep, ep, ep, ep);
            empty.setCornerRadiusDp(20f);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.addView(GlassTheme.label(this, "No Cloned Games in Sandbox", 16f, GlassTheme.TEXT_HIGH, true));
            TextView desc = GlassTheme.label(this,
                    "Tap ADD GAME (+) to clone Free Fire MAX, BGMI, or any installed app/APK into BlackBoxCore.",
                    11.5f, GlassTheme.TEXT_LOW, false);
            desc.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.topMargin = GlassTheme.dp(this, 8f);
            dLp.bottomMargin = GlassTheme.dp(this, 14f);
            empty.addView(desc, dLp);
            TextView cta = GlassTheme.label(this, "＋  ADD FIRST GAME", 12f, 0xFF041018, true);
            cta.setFocusable(true);
            cta.setClickable(true);
            cta.setPadding(GlassTheme.dp(this, 20f), GlassTheme.dp(this, 10f),
                    GlassTheme.dp(this, 20f), GlassTheme.dp(this, 10f));
            cta.setBackground(GlassTheme.focusableGradientPill(
                    this, GlassTheme.CYAN, GlassTheme.EMERALD_LIT, Color.WHITE, 99f));
            cta.setOnClickListener(v -> openAddGameDialog());
            empty.addView(cta);
            gridContainer.addView(empty);
            return;
        }

        int widthDp = Math.round(getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density);
        int cols = widthDp >= 900 ? 3 : (widthDp >= 560 ? 2 : 1);
        int gap = GlassTheme.dp(this, 12f);

        GameCardView.Callbacks cb = new GameCardView.Callbacks() {
            @Override public void onPlay(ApplicationInfo ai, String label) {
                launchInBlackBox(ai.packageName, label);
            }
            @Override public void onOptions(ApplicationInfo ai, String label) {
                GameOptionsSheet.show(MainActivity.this, ai, label, prefs, new GameOptionsSheet.Listener() {
                    @Override public void onPlay(ApplicationInfo info, String lbl) {
                        launchInBlackBox(info.packageName, lbl);
                    }
                    @Override public void onChanged() { refreshClonedGames(); }
                });
            }
        };

        for (int i = 0; i < games.size(); i += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = gap;
            for (int c = 0; c < cols; c++) {
                int idx = i + c;
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c > 0) clp.leftMargin = gap;
                if (idx < games.size()) row.addView(new GameCardView(this, games.get(idx), cb), clp);
                else row.addView(new View(this), clp);
            }
            gridContainer.addView(row, rlp);
        }
    }

    private void openAddGameDialog() {
        new AddGameDialog(this, new AddGameDialog.Listener() {
            @Override public void onPickApkFile() {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try { startActivityForResult(i, REQ_PICK_APK); }
                catch (Throwable t) { Toast.makeText(MainActivity.this, "No file picker found", Toast.LENGTH_SHORT).show(); }
            }
            @Override public void onCloneInstalled(String pkg, String label) {
                clonePackageViaBlackBox(pkg, label);
            }
        }).show();
    }

    private void clonePackageViaBlackBox(String pkg, String label) {
        setBusy(true, "Cloning " + label + " via BlackBoxCore...");
        bg.execute(() -> {
            InstallResult result = BlackBoxCore.get().installPackageAsUser(pkg, NexaApp.DEFAULT_USER_ID);
            if (result != null && result.success) {
                ensureIsolatedMediaAndDirs(pkg);
            }
            main.post(() -> {
                setBusy(false, "");
                if (result != null && result.success) {
                    refreshClonedGames();
                    Toast.makeText(this, label + " cloned into sandbox", Toast.LENGTH_SHORT).show();
                } else {
                    String err = (result != null && result.msg != null) ? result.msg : "Unknown error";
                    Toast.makeText(this, "Clone failed: " + err, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void installApkUriViaBlackBox(Uri uri) {
        setBusy(true, "Installing APK into BlackBoxCore...");
        bg.execute(() -> {
            InstallResult result = BlackBoxCore.get().installPackageAsUser(uri, NexaApp.DEFAULT_USER_ID);
            if (result != null && result.success && result.packageName != null) {
                ensureIsolatedMediaAndDirs(result.packageName);
            }
            main.post(() -> {
                setBusy(false, "");
                if (result != null && result.success) {
                    refreshClonedGames();
                    Toast.makeText(this, "Installed " + result.packageName + " in sandbox", Toast.LENGTH_LONG).show();
                } else {
                    String err = (result != null && result.msg != null) ? result.msg : "Unknown error";
                    Toast.makeText(this, "Install failed: " + err, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void ensureIsolatedMediaAndDirs(String pkg) {
        int u = NexaApp.DEFAULT_USER_ID;
        try {
            File extData = BEnvironment.getExternalDataDir(pkg, u);
            File extObb = BEnvironment.getExternalObbDir(pkg, u);
            File extMedia = new File(BEnvironment.getExternalUserDir(u), "Android/media/" + pkg);
            if (extData != null) extData.mkdirs();
            if (extObb != null) extObb.mkdirs();
            if (extMedia != null) extMedia.mkdirs();
        } catch (Throwable ignored) {}
    }

    private void launchInBlackBox(String pkg, String label) {
        if (!Settings.canDrawOverlays(this)) {
            pendingLaunchPkg = pkg;
            pendingLaunchLabel = label;
            Toast.makeText(this, "Grant Display Over Other Apps to show the floating orb over " + label,
                    Toast.LENGTH_LONG).show();
            requestOverlayPermission();
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                && !Environment.isExternalStorageManager()
                && !storagePromptAttempted) {
            storagePromptAttempted = true;
            pendingLaunchPkg = pkg;
            pendingLaunchLabel = label;
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivityForResult(i, REQ_ALL_FILES);
                return;
            } catch (Throwable ignored) {}
        }

        prefs.setActiveGamePkg(pkg);
        prefs.setOverlayAutoEnabled(true);
        OverlayService.startForGame(this, pkg);
        updateOverlayUi();

        setBusy(true, "Launching " + label + " in BlackBoxCore...");
        bg.execute(() -> {
            boolean ok = false;
            String err = null;
            try {
                ok = BlackBoxCore.get().launchApk(pkg, NexaApp.DEFAULT_USER_ID);
            } catch (Throwable t) {
                err = t.getMessage();
            }
            final boolean launched = ok;
            final String errMsg = err;
            main.post(() -> {
                setBusy(false, "");
                if (!launched) {
                    Toast.makeText(this,
                            "BlackBoxCore failed to launch " + label + (errMsg != null ? (": " + errMsg) : ""),
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void setBusy(boolean show, String text) {
        busyOverlay.setVisibility(show ? View.VISIBLE : View.GONE);
        if (text != null) busyTextTv.setText(text);
    }

    private void refreshRam() {
        RamCleaner.RamStats s = RamCleaner.readStats(this);
        ramValueTv.setText(RamCleaner.formatMb(s.availBytes) + " free  /  " + RamCleaner.formatMb(s.totalBytes));
        ramBar.setProgress(s.usedPct);
        ramBar.getProgressDrawable().setTint(
                s.usedPct >= 82 ? GlassTheme.RUBY : (s.usedPct >= 65 ? GlassTheme.AMBER : GlassTheme.CYAN));
        int last = prefs.getLastRamFreedMb();
        ramSubTv.setText(s.usedPct + "% RAM used" + (last > 0 ? "  •  Last freed " + last + " MB" : ""));
    }

    private void runCleanRam() {
        if (cleaning) return;
        cleaning = true;
        cleanRamBtn.setText("⏳  Cleaning...");
        bg.execute(() -> {
            String activeGame = prefs.getActiveGamePkg();
            RamCleaner.CleanResult res = RamCleaner.cleanBackgroundRam(this, activeGame);
            prefs.setLastRamFreedMb(res.freedMb);
            main.post(() -> {
                cleaning = false;
                cleanRamBtn.setText("🧹  Clean Background RAM");
                if (Settings.canDrawOverlays(this) && prefs.isOverlayAutoEnabled() && !OverlayService.isRunning()) {
                    OverlayService.startForGame(this, activeGame);
                }
                refreshRam();
                Toast.makeText(this,
                        res.freedMb > 0
                                ? ("Freed " + res.freedMb + " MB RAM (NEXAPAD & active game protected)")
                                : ("Background RAM trimmed (NEXAPAD & active game protected)"),
                        Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void updateOverlayUi() {
        boolean granted = Settings.canDrawOverlays(this);
        overlayBanner.setVisibility(granted ? View.GONE : View.VISIBLE);
        boolean on = granted && prefs.isOverlayAutoEnabled();
        overlayToggleBtn.setText(granted ? (on ? "◉  Orb ON" : "○  Orb OFF") : "⚠  Overlay");
    }

    private void toggleOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            requestOverlayPermission();
            return;
        }
        boolean next = !prefs.isOverlayAutoEnabled();
        prefs.setOverlayAutoEnabled(next);
        if (next) OverlayService.startForGame(this, prefs.getActiveGamePkg());
        else OverlayService.stopOverlay(this);
        updateOverlayUi();
    }

    private void requestOverlayPermission() {
        try {
            startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())), REQ_OVERLAY_PERM);
        } catch (Throwable t) {
            Toast.makeText(this, "Enable Display over other apps in Settings", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_APK && resultCode == RESULT_OK && data != null && data.getData() != null) {
            installApkUriViaBlackBox(data.getData());
        } else if (requestCode == REQ_OVERLAY_PERM || requestCode == REQ_ALL_FILES) {
            updateOverlayUi();
            if (pendingLaunchPkg != null && Settings.canDrawOverlays(this)) {
                String p = pendingLaunchPkg, l = pendingLaunchLabel;
                pendingLaunchPkg = null;
                pendingLaunchLabel = null;
                launchInBlackBox(p, l);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshRam();
        updateOverlayUi();
        refreshClonedGames();
        if (Settings.canDrawOverlays(this) && prefs.isOverlayAutoEnabled()) {
            OverlayService.startForGame(this, prefs.getActiveGamePkg());
        }
        deviceWatcher.start(s -> {
            devicePillTv.setText((s.hasMouseOrAirRemote ? "🖱 " : "● ") + s.badgeText);
            devicePillTv.setTextColor(s.hasMouseOrAirRemote ? GlassTheme.EMERALD_LIT : GlassTheme.CYAN_SOFT);
        });
    }

    @Override
    protected void onPause() {
        deviceWatcher.stop();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        bg.shutdownNow();
        super.onDestroy();
    }
}
