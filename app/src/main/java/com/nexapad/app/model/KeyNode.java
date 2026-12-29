package com.nexapad.app.model;

import org.json.JSONObject;

public final class KeyNode {
    public static final int TYPE_TAP = 0;
    public static final int TYPE_TAP_10X = 1;
    public static final int TYPE_SWIPE = 2;
    public static final int TYPE_CAMERA = 3;

    public String id;
    public int type;
    /** Normalized coordinates [0..1] relative to full screen width/height for TV & phone portability */
    public float xNorm;
    public float yNorm;
    /** Swipe destination normalized coordinates [0..1] */
    public float endXNorm;
    public float endYNorm;
    /** Android KeyEvent keyCode (0 = unbound) */
    public int keyCode;
    public String keyLabel;
    /** Creation timestamp / ordering for deterministic 1..5 macro sequence */
    public long createdAt;

    public KeyNode() {}

    public KeyNode(String id, int type, float xNorm, float yNorm) {
        this.id = id;
        this.type = type;
        this.xNorm = clamp01(xNorm);
        this.yNorm = clamp01(yNorm);
        this.endXNorm = clamp01(xNorm + 0.14f);
        this.endYNorm = clamp01(yNorm);
        this.keyCode = 0;
        this.keyLabel = "";
        this.createdAt = System.nanoTime();
    }

    public boolean isBound() {
        return keyCode > 0;
    }

    public String typeShort() {
        switch (type) {
            case TYPE_TAP_10X: return "10x";
            case TYPE_SWIPE: return "SWIPE";
            case TYPE_CAMERA: return "CAM";
            default: return "TAP";
        }
    }

    public static float clamp01(float v) {
        return Math.max(0.03f, Math.min(0.97f, v));
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("type", type);
            o.put("x", xNorm);
            o.put("y", yNorm);
            o.put("ex", endXNorm);
            o.put("ey", endYNorm);
            o.put("kc", keyCode);
            o.put("kl", keyLabel == null ? "" : keyLabel);
            o.put("ts", createdAt);
        } catch (Throwable ignored) {}
        return o;
    }

    public static KeyNode fromJson(JSONObject o) {
        KeyNode n = new KeyNode();
        n.id = o.optString("id", "n_" + System.nanoTime());
        n.type = o.optInt("type", TYPE_TAP);
        n.xNorm = (float) o.optDouble("x", 0.5);
        n.yNorm = (float) o.optDouble("y", 0.5);
        n.endXNorm = (float) o.optDouble("ex", Math.min(0.95, n.xNorm + 0.14));
        n.endYNorm = (float) o.optDouble("ey", n.yNorm);
        n.keyCode = o.optInt("kc", 0);
        n.keyLabel = o.optString("kl", "");
        n.createdAt = o.optLong("ts", System.nanoTime());
        return n;
    }
}
