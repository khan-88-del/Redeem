package com.nexapad.app.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class GameProfile {
    public String packageName;
    public List<KeyNode> nodes = new ArrayList<>();
    /** Camera/mouse pan sensitivity multiplier (0.2x - 4.0x) */
    public float cameraSensitivity = 1.25f;
    /** Reset delay in ms for the 5-node sequential same-key macro (0 = cycle only, no timeout reset) */
    public long macroResetMs = 2500L;
    public boolean cameraEnabled = true;
    public boolean locked = false;

    public GameProfile(String packageName) {
        this.packageName = packageName == null ? "global" : packageName;
    }

    public int countNodesWithKey(int keyCode, String excludeId) {
        if (keyCode <= 0) return 0;
        int c = 0;
        for (KeyNode n : nodes) {
            if (n.keyCode == keyCode && (excludeId == null || !excludeId.equals(n.id))) {
                c++;
            }
        }
        return c;
    }

    public List<KeyNode> getNodesForKey(int keyCode) {
        List<KeyNode> out = new ArrayList<>();
        if (keyCode <= 0) return out;
        for (KeyNode n : nodes) {
            if (n.type != KeyNode.TYPE_CAMERA && n.keyCode == keyCode) {
                out.add(n);
            }
        }
        return out;
    }

    public KeyNode getCameraNode() {
        for (KeyNode n : nodes) {
            if (n.type == KeyNode.TYPE_CAMERA) return n;
        }
        return null;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("pkg", packageName);
            o.put("sens", cameraSensitivity);
            o.put("resetMs", macroResetMs);
            o.put("camOn", cameraEnabled);
            o.put("locked", locked);
            JSONArray arr = new JSONArray();
            for (KeyNode n : nodes) arr.put(n.toJson());
            o.put("nodes", arr);
        } catch (Throwable ignored) {}
        return o;
    }

    public static GameProfile fromJson(String pkg, JSONObject o) {
        GameProfile p = new GameProfile(pkg);
        if (o == null) return p;
        p.cameraSensitivity = (float) Math.max(0.2, Math.min(4.0, o.optDouble("sens", 1.25)));
        p.macroResetMs = o.optLong("resetMs", 2500L);
        p.cameraEnabled = o.optBoolean("camOn", true);
        p.locked = o.optBoolean("locked", false);
        JSONArray arr = o.optJSONArray("nodes");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject no = arr.optJSONObject(i);
                if (no != null) p.nodes.add(KeyNode.fromJson(no));
            }
        }
        return p;
    }
}
