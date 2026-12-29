package com.nexapad.app.input;

import com.nexapad.app.model.GameProfile;
import com.nexapad.app.model.KeyNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 5-node sequential same-key macro engine.
 * Up to MAX_SAME_KEY_NODES (5) circular nodes can share the exact same keyCode.
 * Pressing that key cycles: Node 1 -> Node 2 -> Node 3 -> Node 4 -> Node 5 -> Node 1.
 * Optionally resets back to Node 1 after profile.macroResetMs of inactivity.
 */
public final class MacroSequencer {
    public static final int MAX_SAME_KEY_NODES = 5;

    public static final class Hit {
        public final KeyNode node;
        public final int stepIndex; // 1-based
        public final int totalSteps;

        public Hit(KeyNode node, int stepIndex, int totalSteps) {
            this.node = node;
            this.stepIndex = stepIndex;
            this.totalSteps = totalSteps;
        }
    }

    private static final class Cursor {
        int nextIdx;
        long lastPressMs;
    }

    private final Map<Integer, Cursor> cursors = new HashMap<>();

    public List<KeyNode> orderedNodesForKey(GameProfile profile, int keyCode) {
        List<KeyNode> list = new ArrayList<>();
        if (profile == null || keyCode <= 0) return list;
        for (KeyNode n : profile.nodes) {
            if (n.type != KeyNode.TYPE_CAMERA && n.keyCode == keyCode) {
                list.add(n);
            }
        }
        list.sort(Comparator.comparingLong(a -> a.createdAt));
        if (list.size() > MAX_SAME_KEY_NODES) {
            return new ArrayList<>(list.subList(0, MAX_SAME_KEY_NODES));
        }
        return list;
    }

    /** Returns 1..5 badge index when 2+ nodes share the same keyCode, otherwise 0. */
    public int getBadgeIndex(GameProfile profile, KeyNode node) {
        if (profile == null || node == null || !node.isBound() || node.type == KeyNode.TYPE_CAMERA) {
            return 0;
        }
        List<KeyNode> group = orderedNodesForKey(profile, node.keyCode);
        if (group.size() <= 1) return 0;
        for (int i = 0; i < group.size(); i++) {
            if (group.get(i).id.equals(node.id)) return i + 1;
        }
        return 0;
    }

    public boolean canBindKey(GameProfile profile, int keyCode, String excludingNodeId) {
        if (profile == null || keyCode <= 0) return true;
        return profile.countNodesWithKey(keyCode, excludingNodeId) < MAX_SAME_KEY_NODES;
    }

    public Hit nextHit(GameProfile profile, int keyCode) {
        List<KeyNode> group = orderedNodesForKey(profile, keyCode);
        if (group.isEmpty()) return null;

        long now = android.os.SystemClock.uptimeMillis();
        Cursor cur = cursors.get(keyCode);
        if (cur == null) {
            cur = new Cursor();
            cursors.put(keyCode, cur);
        }

        if (profile.macroResetMs > 0 && cur.lastPressMs > 0 && (now - cur.lastPressMs) > profile.macroResetMs) {
            cur.nextIdx = 0;
        }
        if (cur.nextIdx >= group.size()) {
            cur.nextIdx = 0;
        }

        int picked = cur.nextIdx;
        cur.nextIdx = (picked + 1) % group.size();
        cur.lastPressMs = now;
        return new Hit(group.get(picked), picked + 1, group.size());
    }

    public void resetAll() {
        cursors.clear();
    }

    public void resetKey(int keyCode) {
        cursors.remove(keyCode);
    }
}
