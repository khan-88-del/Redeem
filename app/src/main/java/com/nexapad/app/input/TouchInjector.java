package com.nexapad.app.input;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Zero-root in-process multi-touch MotionEvent injector.
 * Supports simultaneous pointer IDs so Tap, 10x Rapid Burst Tap, directional Swipe,
 * and continuous 360-degree Camera Pan can run concurrently without canceling each other.
 */
public final class TouchInjector {
    private static final int MAX_POINTERS = 8;
    private static final int CAMERA_RELEASE_DELAY_MS = 180;

    private static final class ActivePointer {
        int id;
        float x;
        float y;
        ActivePointer(int id, float x, float y) {
            this.id = id;
            this.x = x;
            this.y = y;
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<ActivePointer> activePointers = new ArrayList<>();
    private View targetView;
    private long gestureDownTime = 0L;
    private int nextPointerId = 0;

    // Camera pan state
    private int cameraPointerId = -1;
    private float camAnchorX = 0f;
    private float camAnchorY = 0f;
    private float camCurrX = 0f;
    private float camCurrY = 0f;
    private float camMaxRadiusPx = 220f;
    private final Runnable cameraReleaseTask = this::releaseCameraPointer;

    // Pre-allocated arrays to keep GC pressure near zero on low-spec Android TVs
    private final MotionEvent.PointerProperties[] propsBuf = new MotionEvent.PointerProperties[MAX_POINTERS];
    private final MotionEvent.PointerCoords[] coordsBuf = new MotionEvent.PointerCoords[MAX_POINTERS];

    public TouchInjector() {
        for (int i = 0; i < MAX_POINTERS; i++) {
            propsBuf[i] = new MotionEvent.PointerProperties();
            coordsBuf[i] = new MotionEvent.PointerCoords();
        }
    }

    public void attachTarget(View target) {
        this.targetView = target;
        if (target != null) {
            float d = target.getResources().getDisplayMetrics().density;
            this.camMaxRadiusPx = 140f * d;
        }
    }

    public void detach() {
        handler.removeCallbacksAndMessages(null);
        releaseAllPointers();
        this.targetView = null;
    }

    public void performTap(float x, float y) {
        final int pid = pointerDown(x, y);
        if (pid < 0) return;
        handler.postDelayed(() -> pointerUp(pid), 40L);
    }

    public void performBurst10x(float x, float y) {
        for (int i = 0; i < 10; i++) {
            long startDelay = i * 48L;
            handler.postDelayed(() -> {
                final int pid = pointerDown(x, y);
                if (pid >= 0) {
                    handler.postDelayed(() -> pointerUp(pid), 22L);
                }
            }, startDelay);
        }
    }

    public void performSwipe(float x1, float y1, float x2, float y2) {
        final int steps = 10;
        final long stepMs = 18L;
        final int pid = pointerDown(x1, y1);
        if (pid < 0) return;
        for (int i = 1; i <= steps; i++) {
            final float t = (float) i / steps;
            final float cx = x1 + (x2 - x1) * t;
            final float cy = y1 + (y2 - y1) * t;
            handler.postDelayed(() -> pointerMove(pid, cx, cy), i * stepMs);
        }
        handler.postDelayed(() -> pointerUp(pid), (steps + 1) * stepMs);
    }

    public void moveCamera(float anchorX, float anchorY, float dx, float dy, float sensitivity) {
        if (targetView == null) return;
        if (Math.abs(dx) < 0.01f && Math.abs(dy) < 0.01f) return;

        float sx = dx * sensitivity;
        float sy = dy * sensitivity;
        camAnchorX = anchorX;
        camAnchorY = anchorY;

        handler.removeCallbacks(cameraReleaseTask);

        if (cameraPointerId < 0) {
            camCurrX = anchorX;
            camCurrY = anchorY;
            cameraPointerId = pointerDown(camCurrX, camCurrY);
            if (cameraPointerId < 0) return;
        }

        float nextX = camCurrX + sx;
        float nextY = camCurrY + sy;
        float offX = nextX - camAnchorX;
        float offY = nextY - camAnchorY;

        // Re-center pointer smoothly when nearing edge so 360-degree camera panning never hits a wall
        if (Math.abs(offX) > camMaxRadiusPx || Math.abs(offY) > camMaxRadiusPx) {
            pointerUp(cameraPointerId);
            camCurrX = camAnchorX;
            camCurrY = camAnchorY;
            cameraPointerId = pointerDown(camCurrX, camCurrY);
            if (cameraPointerId < 0) return;
            nextX = camCurrX + sx;
            nextY = camCurrY + sy;
        }

        camCurrX = clampScreenX(nextX);
        camCurrY = clampScreenY(nextY);
        pointerMove(cameraPointerId, camCurrX, camCurrY);

        handler.postDelayed(cameraReleaseTask, CAMERA_RELEASE_DELAY_MS);
    }

    public void releaseCameraPointer() {
        handler.removeCallbacks(cameraReleaseTask);
        if (cameraPointerId >= 0) {
            int pid = cameraPointerId;
            cameraPointerId = -1;
            pointerUp(pid);
        }
    }

    private float clampScreenX(float x) {
        if (targetView == null || targetView.getWidth() <= 0) return x;
        return Math.max(8f, Math.min(targetView.getWidth() - 8f, x));
    }

    private float clampScreenY(float y) {
        if (targetView == null || targetView.getHeight() <= 0) return y;
        return Math.max(8f, Math.min(targetView.getHeight() - 8f, y));
    }

    private int allocatePointerId() {
        for (int tries = 0; tries < 32; tries++) {
            int cand = (nextPointerId++) & 31;
            boolean used = false;
            for (ActivePointer p : activePointers) {
                if (p.id == cand) { used = true; break; }
            }
            if (!used) return cand;
        }
        return -1;
    }

    private int pointerDown(float x, float y) {
        if (targetView == null || activePointers.size() >= MAX_POINTERS) return -1;
        int pid = allocatePointerId();
        if (pid < 0) return -1;
        long now = SystemClock.uptimeMillis();
        if (activePointers.isEmpty()) gestureDownTime = now;

        activePointers.add(new ActivePointer(pid, x, y));
        int idx = activePointers.size() - 1;
        int action = (idx == 0)
                ? MotionEvent.ACTION_DOWN
                : MotionEvent.ACTION_POINTER_DOWN | (idx << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
        dispatch(now, action);
        return pid;
    }

    private void pointerMove(int pid, float x, float y) {
        if (targetView == null || activePointers.isEmpty()) return;
        for (ActivePointer p : activePointers) {
            if (p.id == pid) {
                p.x = x;
                p.y = y;
                dispatch(SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE);
                return;
            }
        }
    }

    private void pointerUp(int pid) {
        if (targetView == null || activePointers.isEmpty()) return;
        int idx = -1;
        for (int i = 0; i < activePointers.size(); i++) {
            if (activePointers.get(i).id == pid) {
                idx = i;
                break;
            }
        }
        if (idx < 0) return;
        int action = (activePointers.size() == 1)
                ? MotionEvent.ACTION_UP
                : MotionEvent.ACTION_POINTER_UP | (idx << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
        dispatch(SystemClock.uptimeMillis(), action);
        activePointers.remove(idx);
    }

    private void releaseAllPointers() {
        cameraPointerId = -1;
        while (!activePointers.isEmpty()) {
            pointerUp(activePointers.get(activePointers.size() - 1).id);
        }
    }

    private void dispatch(long eventTime, int action) {
        int count = Math.min(activePointers.size(), MAX_POINTERS);
        if (count == 0 || targetView == null) return;
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        for (int i = 0; i < count; i++) {
            ActivePointer p = activePointers.get(i);
            propsBuf[i].clear();
            propsBuf[i].id = p.id;
            propsBuf[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coordsBuf[i].clear();
            coordsBuf[i].x = p.x;
            coordsBuf[i].y = p.y;
            coordsBuf[i].pressure = 1.0f;
            coordsBuf[i].size = 0.5f;
            props[i] = propsBuf[i];
            coords[i] = coordsBuf[i];
        }
        MotionEvent ev = MotionEvent.obtain(
                gestureDownTime, eventTime, action,
                count, props, coords,
                0, 0, 1.0f, 1.0f, 0, 0,
                InputDevice.SOURCE_TOUCHSCREEN, 0
        );
        try {
            targetView.dispatchTouchEvent(ev);
        } catch (Throwable ignored) {
        } finally {
            ev.recycle();
        }
    }
}
