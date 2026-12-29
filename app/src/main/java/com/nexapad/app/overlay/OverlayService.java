package com.nexapad.app.overlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.nexapad.app.MainActivity;
import com.nexapad.app.R;
import com.nexapad.app.core.InputDeviceWatcher;
import com.nexapad.app.core.PrefsStore;
import com.nexapad.app.input.KeyLabelMapper;
import com.nexapad.app.input.MacroSequencer;
import com.nexapad.app.input.NexaWindowInputBridge;
import com.nexapad.app.model.GameProfile;
import com.nexapad.app.model.KeyNode;
import com.nexapad.app.ui.GlassTheme;

import java.util.ArrayList;
import java.util.List;

/**
 * Persistent START_STICKY Foreground specialUse Service hosting the orientation-safe,
 * draggable 3-layer TYPE_APPLICATION_OVERLAY keymapper directly over BlackBoxCore games.
 * Syncs profile edits to NexaWindowInputBridge inside the game process in real time.
 */
public final class OverlayService extends Service {
    public static final String ACTION_START = "com.nexapad.app.overlay.START";
    public static final String ACTION_START_GAME = "com.nexapad.app.overlay.START_GAME";
    public static final String ACTION_STOP = "com.nexapad.app.overlay.STOP";
    public static final String EXTRA_PACKAGE = "extra_pkg";

    private static final String CHANNEL_ID = "nexapad_overlay_ch";
    private static final int NOTIF_ID = 701;

    private static volatile boolean sRunning = false;

    private WindowManager wm;
    private PrefsStore prefs;
    private InputDeviceWatcher deviceWatcher;
    private final MacroSequencer macroSequencer = new MacroSequencer();

    private OverlayKeyRoot nodesRoot;
    private SwipeVectorLayer vectorLayer;
    private FrameLayout nodesLayer;
    private FloatingIconView iconView;
    private QuickMenuView menuView;

    private WindowManager.LayoutParams nodesLp;
    private WindowManager.LayoutParams menuLp;
    private WindowManager.LayoutParams iconLp;

    private GameProfile profile;
    private final List<KeyNodeView> nodeViews = new ArrayList<>();
    private final List<SwipeHandleView> swipeHandles = new ArrayList<>();
    private KeyNodeView listeningNode = null;
    private boolean menuOpen = false;
    private boolean viewsAttached = false;

    private final BroadcastReceiver triggerReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !NexaWindowInputBridge.ACTION_NODE_TRIGGERED.equals(intent.getAction())) return;
            String id = intent.getStringExtra(NexaWindowInputBridge.EXTRA_NODE_ID);
            if (id == null) return;
            for (KeyNodeView nv : nodeViews) {
                if (id.equals(nv.node.id)) {
                    nv.triggerFlash();
                    break;
                }
            }
        }
    };

    public static boolean isRunning() {
        return sRunning;
    }

    public static void startForGame(Context ctx, String pkg) {
        if (!Settings.canDrawOverlays(ctx)) return;
        Intent i = new Intent(ctx, OverlayService.class)
                .setAction(pkg != null && !pkg.isEmpty() ? ACTION_START_GAME : ACTION_START);
        if (pkg != null && !pkg.isEmpty()) i.putExtra(EXTRA_PACKAGE, pkg);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
        else ctx.startService(i);
    }

    public static void stopOverlay(Context ctx) {
        try { ctx.stopService(new Intent(ctx, OverlayService.class)); } catch (Throwable ignored) {}
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sRunning = true;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        prefs = new PrefsStore(this);
        deviceWatcher = new InputDeviceWatcher(this);
        profile = prefs.loadProfile(prefs.getActiveGamePkg());
        startAsForeground();

        IntentFilter filter = new IntentFilter(NexaWindowInputBridge.ACTION_NODE_TRIGGERED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(triggerReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(triggerReceiver, filter);

        if (Settings.canDrawOverlays(this)) createOverlayViews();
        deviceWatcher.start(summary -> {
            if (menuView != null) menuView.updateDeviceBadge(summary.badgeText, summary.hasMouseOrAirRemote);
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!viewsAttached) createOverlayViews();
        if (intent != null && intent.hasExtra(EXTRA_PACKAGE)) {
            String pkg = intent.getStringExtra(EXTRA_PACKAGE);
            if (pkg != null && !pkg.isEmpty()) switchToProfile(pkg);
        }
        return START_STICKY;
    }

    private void switchToProfile(String pkg) {
        cancelListening();
        prefs.setActiveGamePkg(pkg);
        profile = prefs.loadProfile(pkg);
        if (menuView != null) {
            menuView.setSensitivity(profile.cameraSensitivity);
            menuView.setMacroResetMs(profile.macroResetMs);
            menuView.setLocked(profile.locked);
        }
        if (iconView != null) iconView.setLocked(profile.locked);
        rebuildNodeViews();
        applyNodesWindowFlags();
        syncProfileToGame();
    }

    private void syncProfileToGame() {
        prefs.saveProfile(profile);
        try {
            Intent b = new Intent(NexaWindowInputBridge.ACTION_PROFILE_UPDATED);
            b.setPackage(getPackageName());
            b.putExtra(NexaWindowInputBridge.EXTRA_PACKAGE, profile.packageName);
            b.putExtra(NexaWindowInputBridge.EXTRA_PROFILE_JSON, profile.toJson().toString());
            sendBroadcast(b);
        } catch (Throwable ignored) {}
    }

    private void startAsForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            nm.createNotificationChannel(ch);
        }
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notif = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(getString(R.string.notif_title))
                .setContentText("Active over BlackBoxCore sandboxed game")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        startForeground(NOTIF_ID, notif);
    }

    private void createOverlayViews() {
        if (wm == null || viewsAttached) return;
        DisplayMetrics dm = getResources().getDisplayMetrics();

        // 1. Full-screen mapping nodes layer (lowest z-order)
        nodesRoot = new OverlayKeyRoot(this);
        vectorLayer = new SwipeVectorLayer(this);
        nodesRoot.addView(vectorLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        nodesLayer = new FrameLayout(this);
        nodesLayer.setOnClickListener(v -> cancelListening());
        nodesRoot.addView(nodesLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        nodesLp = new WindowManager.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        nodesLp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= 31) nodesLp.alpha = 0.78f;

        // 2. Quick Menu card (middle z-order)
        int menuW = Math.min(GlassTheme.dp(this, 256f), Math.max(GlassTheme.dp(this, 200f), dm.widthPixels - GlassTheme.dp(this, 32f)));
        menuLp = new WindowManager.LayoutParams(
                menuW, ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        menuLp.gravity = Gravity.TOP | Gravity.START;
        menuLp.x = Math.max(8, dm.widthPixels - menuW - GlassTheme.dp(this, 16f));
        menuLp.y = clamp(GlassTheme.dp(this, 72f), 8, Math.max(8, dm.heightPixels - GlassTheme.dp(this, 280f)));

        menuView = new QuickMenuView(this, true, new QuickMenuView.Listener() {
            @Override public void onAddTap() { spawnNode(KeyNode.TYPE_TAP); }
            @Override public void onAddTap10x() { spawnNode(KeyNode.TYPE_TAP_10X); }
            @Override public void onAddSwipe() { spawnNode(KeyNode.TYPE_SWIPE); }
            @Override public void onAddCamera() { spawnOrFocusCameraNode(); }
            @Override public void onSensitivityChanged(float sensitivity) {
                profile.cameraSensitivity = sensitivity;
                for (KeyNodeView nv : nodeViews) nv.setCameraSensitivity(sensitivity);
                syncProfileToGame();
            }
            @Override public void onToggleLock() { setLocked(!profile.locked); }
            @Override public void onCycleMacroReset() { cycleMacroReset(); }
            @Override public void onClearAll() { clearAllNodes(); }
            @Override public void onCloseMenu() { toggleMenu(false); }
            @Override public void onExitGame() {
                prefs.setOverlayAutoEnabled(false);
                stopSelf();
            }
        });
        menuView.setVisibility(View.GONE);
        menuView.setSensitivity(profile.cameraSensitivity);
        menuView.setMacroResetMs(profile.macroResetMs);
        menuView.setLocked(profile.locked);
        if (deviceWatcher != null) {
            InputDeviceWatcher.DeviceSummary s = deviceWatcher.getCurrent();
            menuView.updateDeviceBadge(s.badgeText, s.hasMouseOrAirRemote);
        }

        // 3. Draggable Floating Circle Icon / orb (topmost z-order)
        int orbSize = GlassTheme.dp(this, 54f);
        iconLp = new WindowManager.LayoutParams(
                orbSize, orbSize,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        iconLp.gravity = Gravity.TOP | Gravity.START;
        int defOrbX = Math.max(0, dm.widthPixels - orbSize - GlassTheme.dp(this, 12f));
        int defOrbY = Math.round(dm.heightPixels * 0.56f);
        iconLp.x = clamp(prefs.getOrbX(defOrbX), 0, Math.max(0, dm.widthPixels - orbSize));
        iconLp.y = clamp(prefs.getOrbY(defOrbY), 0, Math.max(0, dm.heightPixels - orbSize));

        iconView = new FloatingIconView(this);
        iconView.setLocked(profile.locked);
        iconView.setOnClickListener(v -> {
            GlassTheme.haptic(v);
            toggleMenu(!menuOpen);
        });
        iconView.setOnTouchListener(new View.OnTouchListener() {
            float dx0, dy0;
            int sx, sy;
            boolean moved;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dx0 = e.getRawX();
                        dy0 = e.getRawY();
                        sx = iconLp.x;
                        sy = iconLp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - dx0;
                        float dy = e.getRawY() - dy0;
                        if (Math.hypot(dx, dy) > GlassTheme.dp(OverlayService.this, 6f)) moved = true;
                        if (moved) {
                            DisplayMetrics cur = getResources().getDisplayMetrics();
                            iconLp.x = clamp(sx + Math.round(dx), 0, Math.max(0, cur.widthPixels - iconLp.width));
                            iconLp.y = clamp(sy + Math.round(dy), 0, Math.max(0, cur.heightPixels - iconLp.height));
                            try { wm.updateViewLayout(iconView, iconLp); } catch (Throwable ignored) {}
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (!moved) v.performClick();
                        else prefs.saveOrbPos(iconLp.x, iconLp.y);
                        return true;
                }
                return false;
            }
        });

        try {
            wm.addView(nodesRoot, nodesLp);
            wm.addView(menuView, menuLp);
            wm.addView(iconView, iconLp);
            viewsAttached = true;
            nodesRoot.post(() -> {
                rebuildNodeViews();
                applyNodesWindowFlags();
            });
        } catch (Throwable t) {
            Toast.makeText(this, "Overlay error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!viewsAttached || wm == null) return;
        nodesRoot.post(() -> {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int sw = Math.max(1, dm.widthPixels);
            int sh = Math.max(1, dm.heightPixels);

            // Clamp floating orb strictly inside current portrait/landscape bounds
            iconLp.x = clamp(iconLp.x, 0, Math.max(0, sw - iconLp.width));
            iconLp.y = clamp(iconLp.y, 0, Math.max(0, sh - iconLp.height));
            prefs.saveOrbPos(iconLp.x, iconLp.y);
            try { wm.updateViewLayout(iconView, iconLp); } catch (Throwable ignored) {}

            // Clamp Quick Menu strictly inside current screen bounds
            int menuW = Math.min(GlassTheme.dp(this, 256f), Math.max(GlassTheme.dp(this, 200f), sw - GlassTheme.dp(this, 32f)));
            menuLp.width = menuW;
            menuLp.x = clamp(menuLp.x, 8, Math.max(8, sw - menuW - 8));
            menuLp.y = clamp(menuLp.y, 8, Math.max(8, sh - GlassTheme.dp(this, 260f)));
            try { wm.updateViewLayout(menuView, menuLp); } catch (Throwable ignored) {}

            for (KeyNodeView nv : nodeViews) positionNodeView(nv, sw, sh);
            for (SwipeHandleView shv : swipeHandles) positionSwipeHandle(shv, sw, sh);
            if (vectorLayer != null) vectorLayer.invalidate();
        });
    }

    private void toggleMenu(boolean open) {
        menuOpen = open;
        if (iconView != null) iconView.setExpanded(open);
        if (menuView != null) menuView.setVisibility(open ? View.VISIBLE : View.GONE);
        if (open) {
            cancelListening();
            applyMenuFlags(true);
            menuView.requestFocus();
        } else {
            applyMenuFlags(false);
        }
    }

    private void setLocked(boolean locked) {
        profile.locked = locked;
        if (locked) {
            cancelListening();
            toggleMenu(false);
        }
        if (iconView != null) iconView.setLocked(locked);
        if (menuView != null) menuView.setLocked(locked);
        for (KeyNodeView nv : nodeViews) nv.setLocked(locked);
        for (SwipeHandleView sh : swipeHandles) sh.setVisibility(locked ? View.GONE : View.VISIBLE);
        if (vectorLayer != null) {
            vectorLayer.setLocked(locked);
            vectorLayer.invalidate();
        }
        macroSequencer.resetAll();
        applyNodesWindowFlags();
        syncProfileToGame();
    }

    private void applyMenuFlags(boolean focusable) {
        if (!viewsAttached || menuView == null || menuLp == null) return;
        if (focusable) menuLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        else menuLp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        try { wm.updateViewLayout(menuView, menuLp); } catch (Throwable ignored) {}
    }

    private void applyNodesWindowFlags() {
        if (!viewsAttached || nodesRoot == null || nodesLp == null) return;
        boolean passThrough = profile.locked || profile.nodes.isEmpty();
        boolean listenKeys = (listeningNode != null) && !profile.locked;

        if (passThrough) {
            nodesLp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            nodesLp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            nodesLp.alpha = 0.72f;
        } else {
            nodesLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            if (listenKeys) nodesLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            else nodesLp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            nodesLp.alpha = 1.0f;
        }
        try { wm.updateViewLayout(nodesRoot, nodesLp); } catch (Throwable ignored) {}
        if (listenKeys) {
            nodesRoot.setFocusableInTouchMode(true);
            nodesRoot.requestFocus();
        }
    }

    private void spawnNode(int type) {
        if (profile.locked) setLocked(false);
        int idx = profile.nodes.size() % 6;
        KeyNode node = new KeyNode("n_" + System.nanoTime(), type, 0.28f + idx * 0.07f, 0.42f + (idx % 3) * 0.09f);
        profile.nodes.add(node);
        addNodeView(node);
        refreshSequenceBadges();
        vectorLayer.invalidate();
        syncProfileToGame();
        startListening(nodeViews.get(nodeViews.size() - 1));
    }

    private void spawnOrFocusCameraNode() {
        if (profile.locked) setLocked(false);
        KeyNode existing = profile.getCameraNode();
        if (existing != null) {
            for (KeyNodeView nv : nodeViews) {
                if (nv.node.id.equals(existing.id)) nv.triggerFlash();
            }
            return;
        }
        KeyNode cam = new KeyNode("cam_" + System.nanoTime(), KeyNode.TYPE_CAMERA, 0.72f, 0.50f);
        profile.nodes.add(cam);
        addNodeView(cam);
        syncProfileToGame();
        applyNodesWindowFlags();
    }

    private void startListening(KeyNodeView nv) {
        if (nv.node.type == KeyNode.TYPE_CAMERA || profile.locked) return;
        cancelListening();
        listeningNode = nv;
        nv.setListening(true);
        applyMenuFlags(false);
        applyNodesWindowFlags();
    }

    private void cancelListening() {
        if (listeningNode != null) {
            listeningNode.setListening(false);
            listeningNode = null;
            applyNodesWindowFlags();
        }
    }

    private void bindKeyToListeningNode(int keyCode) {
        if (listeningNode == null) return;
        KeyNode target = listeningNode.node;
        if (!macroSequencer.canBindKey(profile, keyCode, target.id)) {
            Toast.makeText(this, "Max 5 nodes per key (" + KeyLabelMapper.labelFor(keyCode) + ")",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        target.keyCode = keyCode;
        target.keyLabel = KeyLabelMapper.labelFor(keyCode);
        listeningNode.setListening(false);
        listeningNode.invalidate();
        listeningNode = null;
        refreshSequenceBadges();
        applyNodesWindowFlags();
        syncProfileToGame();
    }

    private void removeNode(KeyNodeView nv) {
        if (listeningNode == nv) listeningNode = null;
        profile.nodes.remove(nv.node);
        nodesLayer.removeView(nv);
        nodeViews.remove(nv);
        for (int i = swipeHandles.size() - 1; i >= 0; i--) {
            if (swipeHandles.get(i).node.id.equals(nv.node.id)) {
                nodesLayer.removeView(swipeHandles.remove(i));
            }
        }
        refreshSequenceBadges();
        vectorLayer.invalidate();
        applyNodesWindowFlags();
        syncProfileToGame();
    }

    private void clearAllNodes() {
        cancelListening();
        profile.nodes.clear();
        nodesLayer.removeAllViews();
        nodeViews.clear();
        swipeHandles.clear();
        macroSequencer.resetAll();
        vectorLayer.invalidate();
        applyNodesWindowFlags();
        syncProfileToGame();
    }

    private void cycleMacroReset() {
        long cur = profile.macroResetMs;
        profile.macroResetMs = (cur == 0L) ? 1500L : (cur == 1500L ? 2500L : (cur == 2500L ? 4000L : 0L));
        if (menuView != null) menuView.setMacroResetMs(profile.macroResetMs);
        syncProfileToGame();
    }

    private void rebuildNodeViews() {
        if (nodesLayer == null) return;
        nodesLayer.removeAllViews();
        nodeViews.clear();
        swipeHandles.clear();
        for (KeyNode n : profile.nodes) addNodeView(n);
        refreshSequenceBadges();
        if (vectorLayer != null) {
            vectorLayer.setLocked(profile.locked);
            vectorLayer.invalidate();
        }
    }

    private void addNodeView(KeyNode node) {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        KeyNodeView nv = new KeyNodeView(this, node);
        nv.setCameraSensitivity(profile.cameraSensitivity);
        nv.setLocked(profile.locked);
        int sz = nv.desiredSizePx();
        nodesLayer.addView(nv, new FrameLayout.LayoutParams(sz, sz));
        positionNodeView(nv, dm.widthPixels, dm.heightPixels);
        attachNodeTouch(nv);
        nodeViews.add(nv);

        if (node.type == KeyNode.TYPE_SWIPE) {
            SwipeHandleView sh = new SwipeHandleView(this, node);
            int hs = GlassTheme.dp(this, 36f);
            sh.setVisibility(profile.locked ? View.GONE : View.VISIBLE);
            nodesLayer.addView(sh, new FrameLayout.LayoutParams(hs, hs));
            positionSwipeHandle(sh, dm.widthPixels, dm.heightPixels);
            attachSwipeHandleTouch(sh);
            swipeHandles.add(sh);
        }
    }

    private void positionNodeView(KeyNodeView nv, int w, int h) {
        int sz = nv.desiredSizePx();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) nv.getLayoutParams();
        lp.leftMargin = Math.round(nv.node.xNorm * w - sz * 0.5f);
        lp.topMargin = Math.round(nv.node.yNorm * h - sz * 0.5f);
        nv.setLayoutParams(lp);
    }

    private void positionSwipeHandle(SwipeHandleView sh, int w, int h) {
        int sz = sh.getLayoutParams().width;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) sh.getLayoutParams();
        lp.leftMargin = Math.round(sh.node.endXNorm * w - sz * 0.5f);
        lp.topMargin = Math.round(sh.node.endYNorm * h - sz * 0.5f);
        sh.setLayoutParams(lp);
    }

    private void refreshSequenceBadges() {
        for (KeyNodeView nv : nodeViews) nv.setSequenceBadge(macroSequencer.getBadgeIndex(profile, nv.node));
    }

    private void attachNodeTouch(KeyNodeView nv) {
        nv.setOnTouchListener(new View.OnTouchListener() {
            float downRawX, downRawY, startLeft, startTop;
            boolean moved, hitClose;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (profile.locked) return false;
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
                DisplayMetrics dm = getResources().getDisplayMetrics();
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        hitClose = nv.hitCloseButton(e.getX(), e.getY());
                        downRawX = e.getRawX();
                        downRawY = e.getRawY();
                        startLeft = lp.leftMargin;
                        startTop = lp.topMargin;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (hitClose) return true;
                        float dx = e.getRawX() - downRawX;
                        float dy = e.getRawY() - downRawY;
                        if (Math.hypot(dx, dy) > GlassTheme.dp(OverlayService.this, 5f)) moved = true;
                        int nl = clamp(Math.round(startLeft + dx), -v.getWidth() / 4, dm.widthPixels - (v.getWidth() * 3) / 4);
                        int nt = clamp(Math.round(startTop + dy), -v.getHeight() / 4, dm.heightPixels - (v.getHeight() * 3) / 4);
                        lp.leftMargin = nl;
                        lp.topMargin = nt;
                        v.setLayoutParams(lp);
                        nv.node.xNorm = KeyNode.clamp01((nl + v.getWidth() * 0.5f) / Math.max(1, dm.widthPixels));
                        nv.node.yNorm = KeyNode.clamp01((nt + v.getHeight() * 0.5f) / Math.max(1, dm.heightPixels));
                        vectorLayer.invalidate();
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (hitClose) { GlassTheme.haptic(v); removeNode(nv); }
                        else if (!moved) { GlassTheme.haptic(v); startListening(nv); }
                        else syncProfileToGame();
                        return true;
                }
                return false;
            }
        });
    }

    private void attachSwipeHandleTouch(SwipeHandleView sh) {
        sh.setOnTouchListener(new View.OnTouchListener() {
            float downRawX, downRawY, startLeft, startTop;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (profile.locked) return false;
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
                DisplayMetrics dm = getResources().getDisplayMetrics();
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawX = e.getRawX();
                        downRawY = e.getRawY();
                        startLeft = lp.leftMargin;
                        startTop = lp.topMargin;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int nl = clamp(Math.round(startLeft + (e.getRawX() - downRawX)), 0, dm.widthPixels - v.getWidth());
                        int nt = clamp(Math.round(startTop + (e.getRawY() - downRawY)), 0, dm.heightPixels - v.getHeight());
                        lp.leftMargin = nl;
                        lp.topMargin = nt;
                        v.setLayoutParams(lp);
                        sh.node.endXNorm = KeyNode.clamp01((nl + v.getWidth() * 0.5f) / Math.max(1, dm.widthPixels));
                        sh.node.endYNorm = KeyNode.clamp01((nt + v.getHeight() * 0.5f) / Math.max(1, dm.heightPixels));
                        vectorLayer.invalidate();
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        syncProfileToGame();
                        return true;
                }
                return false;
            }
        });
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    @Override
    public void onDestroy() {
        sRunning = false;
        try { unregisterReceiver(triggerReceiver); } catch (Throwable ignored) {}
        if (deviceWatcher != null) deviceWatcher.stop();
        if (wm != null && viewsAttached) {
            try { if (iconView != null) wm.removeView(iconView); } catch (Throwable ignored) {}
            try { if (menuView != null) wm.removeView(menuView); } catch (Throwable ignored) {}
            try { if (nodesRoot != null) wm.removeView(nodesRoot); } catch (Throwable ignored) {}
        }
        viewsAttached = false;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private final class OverlayKeyRoot extends FrameLayout {
        OverlayKeyRoot(Context c) { super(c); }
        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            if (listeningNode != null && event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (event.getKeyCode() == KeyEvent.KEYCODE_ESCAPE) cancelListening();
                else bindKeyToListeningNode(event.getKeyCode());
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
    }

    private final class SwipeVectorLayer extends View {
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private boolean locked = false;

        SwipeVectorLayer(Context c) {
            super(c);
            float d = c.getResources().getDisplayMetrics().density;
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(2.6f * d);
            linePaint.setColor(GlassTheme.withAlpha(GlassTheme.PURPLE, 0.85f));
            linePaint.setPathEffect(new DashPathEffect(new float[]{10f * d, 7f * d}, 0f));
            arrowPaint.setStyle(Paint.Style.FILL);
            arrowPaint.setColor(GlassTheme.PURPLE);
        }

        void setLocked(boolean locked) {
            this.locked = locked;
            setVisibility(locked ? View.GONE : View.VISIBLE);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (locked || profile == null) return;
            float w = getWidth(), h = getHeight();
            float d = getResources().getDisplayMetrics().density;
            for (KeyNode n : profile.nodes) {
                if (n.type != KeyNode.TYPE_SWIPE) continue;
                float x1 = n.xNorm * w, y1 = n.yNorm * h;
                float x2 = n.endXNorm * w, y2 = n.endYNorm * h;
                canvas.drawLine(x1, y1, x2, y2, linePaint);
                double ang = Math.atan2(y2 - y1, x2 - x1);
                float len = 12f * d;
                path.reset();
                path.moveTo(x2, y2);
                path.lineTo((float) (x2 - len * Math.cos(ang - 0.5)), (float) (y2 - len * Math.sin(ang - 0.5)));
                path.lineTo((float) (x2 - len * Math.cos(ang + 0.5)), (float) (y2 - len * Math.sin(ang + 0.5)));
                path.close();
                canvas.drawPath(path, arrowPaint);
            }
        }
    }

    private static final class SwipeHandleView extends View {
        final KeyNode node;
        private final Paint outer = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);

        SwipeHandleView(Context c, KeyNode node) {
            super(c);
            this.node = node;
            float d = c.getResources().getDisplayMetrics().density;
            outer.setStyle(Paint.Style.STROKE);
            outer.setStrokeWidth(2.2f * d);
            outer.setColor(GlassTheme.PURPLE);
            inner.setStyle(Paint.Style.FILL);
            inner.setColor(0xDD1A1038);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() * 0.5f, cy = getHeight() * 0.5f;
            float r = Math.min(cx, cy) * 0.68f;
            canvas.drawCircle(cx, cy, r, inner);
            canvas.drawCircle(cx, cy, r, outer);
            canvas.drawCircle(cx, cy, r * 0.28f, outer);
        }
    }
}
