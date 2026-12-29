package com.nexapad.app.input;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.view.ActionMode;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import com.nexapad.app.core.PrefsStore;
import com.nexapad.app.model.GameProfile;
import com.nexapad.app.model.KeyNode;

import org.json.JSONObject;

import java.lang.ref.WeakReference;

/**
 * In-process Window.Callback bridge running inside BlackBoxCore's virtualized game Activity.
 * Receives real-time profile updates from OverlayService via package-scoped internal broadcasts,
 * runs the 5-node sequential same-key macro, and dispatches multi-touch MotionEvents
 * (Tap, 10x Tap, Swipe, 360-degree Camera Pan) straight to the game's DecorView.
 * Zero root, zero Accessibility Service.
 */
public final class NexaWindowInputBridge {
    public static final String ACTION_PROFILE_UPDATED = "com.nexapad.app.ACTION_PROFILE_UPDATED";
    public static final String ACTION_NODE_TRIGGERED = "com.nexapad.app.ACTION_NODE_TRIGGERED";
    public static final String EXTRA_PACKAGE = "extra_pkg";
    public static final String EXTRA_PROFILE_JSON = "extra_profile_json";
    public static final String EXTRA_NODE_ID = "extra_node_id";

    private final Context appCtx;
    private final PrefsStore prefs;
    private final TouchInjector injector = new TouchInjector();
    private final MacroSequencer macro = new MacroSequencer();

    private WeakReference<Activity> activityRef = new WeakReference<>(null);
    private GameProfile profile;
    private boolean receiverRegistered = false;
    private boolean mouseInit = false;
    private float lastMouseX = 0f, lastMouseY = 0f;

    private final BroadcastReceiver profileReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !ACTION_PROFILE_UPDATED.equals(intent.getAction())) return;
            String pkg = intent.getStringExtra(EXTRA_PACKAGE);
            String json = intent.getStringExtra(EXTRA_PROFILE_JSON);
            if (json != null && !json.isEmpty()) {
                try {
                    profile = GameProfile.fromJson(pkg != null ? pkg : prefs.getActiveGamePkg(), new JSONObject(json));
                    macro.resetAll();
                } catch (Throwable ignored) {}
            } else {
                profile = prefs.loadProfile(pkg != null ? pkg : prefs.getActiveGamePkg());
                macro.resetAll();
            }
            if (profile != null && !profile.locked) {
                injector.releaseCameraPointer();
            }
        }
    };

    public NexaWindowInputBridge(Context ctx) {
        this.appCtx = ctx.getApplicationContext();
        this.prefs = new PrefsStore(this.appCtx);
        this.profile = prefs.loadProfile(prefs.getActiveGamePkg());
        registerReceiverIfNeeded();
    }

    private void registerReceiverIfNeeded() {
        if (receiverRegistered) return;
        try {
            IntentFilter filter = new IntentFilter(ACTION_PROFILE_UPDATED);
            if (Build.VERSION.SDK_INT >= 33) {
                appCtx.registerReceiver(profileReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                appCtx.registerReceiver(profileReceiver, filter);
            }
            receiverRegistered = true;
        } catch (Throwable ignored) {}
    }

    public void attachActivity(Activity activity) {
        if (activity == null) return;
        registerReceiverIfNeeded();
        activityRef = new WeakReference<>(activity);
        profile = prefs.loadProfile(prefs.getActiveGamePkg());

        Window win = activity.getWindow();
        if (win == null) return;
        View decor = win.getDecorView();
        injector.attachTarget(decor);

        Window.Callback current = win.getCallback();
        if (!(current instanceof DelegatingCallback)) {
            win.setCallback(new DelegatingCallback(current));
        }

        // Capture relative mouse/air-remote pointer events when locked
        decor.setOnCapturedPointerListener((v, ev) -> handleCapturedPointer(ev));
    }

    public void detachActivity(Activity activity) {
        Activity cur = activityRef.get();
        if (cur == activity) {
            injector.releaseCameraPointer();
            activityRef = new WeakReference<>(null);
        }
    }

    private boolean handleKeyEvent(KeyEvent event) {
        if (profile == null || !profile.locked) return false;
        if (event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() != 0) return false;

        MacroSequencer.Hit hit = macro.nextHit(profile, event.getKeyCode());
        if (hit == null) return false;

        Activity act = activityRef.get();
        if (act == null || act.getWindow() == null) return false;
        View decor = act.getWindow().getDecorView();
        float w = Math.max(1, decor.getWidth());
        float h = Math.max(1, decor.getHeight());
        KeyNode n = hit.node;
        float x = n.xNorm * w;
        float y = n.yNorm * h;

        switch (n.type) {
            case KeyNode.TYPE_TAP_10X:
                injector.performBurst10x(x, y);
                break;
            case KeyNode.TYPE_SWIPE:
                injector.performSwipe(x, y, n.endXNorm * w, n.endYNorm * h);
                break;
            default:
                injector.performTap(x, y);
                break;
        }

        // Flash the triggered node on OverlayService
        try {
            Intent flash = new Intent(ACTION_NODE_TRIGGERED);
            flash.setPackage(appCtx.getPackageName());
            flash.putExtra(EXTRA_NODE_ID, n.id);
            appCtx.sendBroadcast(flash);
        } catch (Throwable ignored) {}
        return true;
    }

    private boolean handleGenericMotion(MotionEvent event) {
        if (profile == null || !profile.locked || !profile.cameraEnabled) return false;
        int src = event.getSource();
        boolean isPointer = (src & InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
                || (src & InputDevice.SOURCE_MOUSE_RELATIVE) == InputDevice.SOURCE_MOUSE_RELATIVE
                || (src & InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD;
        if (!isPointer) return false;

        KeyNode cam = profile.getCameraNode();
        Activity act = activityRef.get();
        if (cam == null || act == null || act.getWindow() == null) return false;

        if (event.getAction() == MotionEvent.ACTION_HOVER_MOVE || event.getAction() == MotionEvent.ACTION_MOVE) {
            float dx = 0f, dy = 0f;
            float rx = event.getAxisValue(MotionEvent.AXIS_RELATIVE_X);
            float ry = event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y);
            if (Math.abs(rx) > 0.001f || Math.abs(ry) > 0.001f) {
                dx = rx;
                dy = ry;
            } else {
                float cx = event.getX(), cy = event.getY();
                if (mouseInit) {
                    dx = cx - lastMouseX;
                    dy = cy - lastMouseY;
                    if (Math.abs(dx) > 220f || Math.abs(dy) > 220f) { dx = 0f; dy = 0f; }
                }
                lastMouseX = cx;
                lastMouseY = cy;
                mouseInit = true;
            }
            if (Math.abs(dx) > 0.1f || Math.abs(dy) > 0.1f) {
                View decor = act.getWindow().getDecorView();
                injector.moveCamera(cam.xNorm * decor.getWidth(), cam.yNorm * decor.getHeight(),
                        dx, dy, profile.cameraSensitivity);
                return true;
            }
        }
        return false;
    }

    private boolean handleCapturedPointer(MotionEvent event) {
        if (profile == null || !profile.locked || !profile.cameraEnabled) return false;
        KeyNode cam = profile.getCameraNode();
        Activity act = activityRef.get();
        if (cam == null || act == null || act.getWindow() == null) return false;
        float dx = event.getX(), dy = event.getY();
        if (Math.abs(dx) > 0.05f || Math.abs(dy) > 0.05f) {
            View decor = act.getWindow().getDecorView();
            injector.moveCamera(cam.xNorm * decor.getWidth(), cam.yNorm * decor.getHeight(),
                    dx, dy, profile.cameraSensitivity);
            return true;
        }
        return false;
    }

    private final class DelegatingCallback implements Window.Callback {
        private final Window.Callback base;
        DelegatingCallback(Window.Callback base) { this.base = base; }

        @Override public boolean dispatchKeyEvent(KeyEvent event) {
            return handleKeyEvent(event) || (base != null && base.dispatchKeyEvent(event));
        }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
            return handleGenericMotion(event) || (base != null && base.dispatchGenericMotionEvent(event));
        }
        @Override public boolean dispatchKeyShortcutEvent(KeyEvent event) {
            return base != null && base.dispatchKeyShortcutEvent(event);
        }
        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            return base != null && base.dispatchTouchEvent(event);
        }
        @Override public boolean dispatchTrackballEvent(MotionEvent event) {
            return base != null && base.dispatchTrackballEvent(event);
        }
        @Override public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent event) {
            return base != null && base.dispatchPopulateAccessibilityEvent(event);
        }
        @Override public View onCreatePanelView(int featureId) {
            return base != null ? base.onCreatePanelView(featureId) : null;
        }
        @Override public boolean onCreatePanelMenu(int featureId, Menu menu) {
            return base != null && base.onCreatePanelMenu(featureId, menu);
        }
        @Override public boolean onPreparePanel(int featureId, View view, Menu menu) {
            return base != null && base.onPreparePanel(featureId, view, menu);
        }
        @Override public boolean onMenuOpened(int featureId, Menu menu) {
            return base != null && base.onMenuOpened(featureId, menu);
        }
        @Override public boolean onMenuItemSelected(int featureId, MenuItem item) {
            return base != null && base.onMenuItemSelected(featureId, item);
        }
        @Override public void onWindowAttributesChanged(WindowManager.LayoutParams attrs) {
            if (base != null) base.onWindowAttributesChanged(attrs);
        }
        @Override public void onContentChanged() {
            if (base != null) base.onContentChanged();
        }
        @Override public void onWindowFocusChanged(boolean hasFocus) {
            if (base != null) base.onWindowFocusChanged(hasFocus);
        }
        @Override public void onAttachedToWindow() {
            if (base != null) base.onAttachedToWindow();
        }
        @Override public void onDetachedFromWindow() {
            if (base != null) base.onDetachedFromWindow();
        }
        @Override public void onPanelClosed(int featureId, Menu menu) {
            if (base != null) base.onPanelClosed(featureId, menu);
        }
        @Override public boolean onSearchRequested() {
            return base != null && base.onSearchRequested();
        }
        @Override public boolean onSearchRequested(SearchEvent searchEvent) {
            return base != null && base.onSearchRequested(searchEvent);
        }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) {
            return base != null ? base.onWindowStartingActionMode(callback) : null;
        }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) {
            return base != null ? base.onWindowStartingActionMode(callback, type) : null;
        }
        @Override public void onActionModeStarted(ActionMode mode) {
            if (base != null) base.onActionModeStarted(mode);
        }
        @Override public void onActionModeFinished(ActionMode mode) {
            if (base != null) base.onActionModeFinished(mode);
        }
    }
}
