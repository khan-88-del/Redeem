package com.nexapad.app.core;

import android.content.Context;
import android.content.SharedPreferences;

import com.nexapad.app.model.GameProfile;

import org.json.JSONObject;

/**
 * Multi-process-safe SharedPreferences store for per-game keymap profiles,
 * floating orb coordinates, and active virtualized game tracking.
 * Cloned app records live exclusively inside BlackBoxCore (not duplicated here).
 */
public final class PrefsStore {
    private static final String PREF_NAME = "nexapad_bb_prefs";
    private static final String KEY_PROFILE_PREFIX = "profile_v1_";
    private static final String KEY_OVERLAY_AUTO = "overlay_auto";
    private static final String KEY_ORB_X = "orb_x";
    private static final String KEY_ORB_Y = "orb_y";
    private static final String KEY_LAST_RAM_FREED = "last_ram_freed_mb";
    private static final String KEY_ACTIVE_GAME_PKG = "active_game_pkg";

    private final SharedPreferences sp;

    public PrefsStore(Context ctx) {
        this.sp = ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public GameProfile loadProfile(String pkg) {
        String key = KEY_PROFILE_PREFIX + (pkg == null || pkg.isEmpty() ? "global" : pkg);
        String raw = sp.getString(key, null);
        if (raw == null || raw.isEmpty()) return new GameProfile(pkg);
        try {
            return GameProfile.fromJson(pkg, new JSONObject(raw));
        } catch (Throwable ignored) {
            return new GameProfile(pkg);
        }
    }

    public void saveProfile(GameProfile profile) {
        if (profile == null) return;
        String pkg = (profile.packageName == null || profile.packageName.isEmpty()) ? "global" : profile.packageName;
        sp.edit().putString(KEY_PROFILE_PREFIX + pkg, profile.toJson().toString()).commit();
    }

    public void removeProfile(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        sp.edit().remove(KEY_PROFILE_PREFIX + pkg).commit();
    }

    public boolean isOverlayAutoEnabled() { return sp.getBoolean(KEY_OVERLAY_AUTO, true); }
    public void setOverlayAutoEnabled(boolean on) { sp.edit().putBoolean(KEY_OVERLAY_AUTO, on).apply(); }

    public int getOrbX(int def) { return sp.getInt(KEY_ORB_X, def); }
    public int getOrbY(int def) { return sp.getInt(KEY_ORB_Y, def); }

    public void saveOrbPos(int x, int y) {
        sp.edit().putInt(KEY_ORB_X, x).putInt(KEY_ORB_Y, y).apply();
    }

    public int getLastRamFreedMb() { return sp.getInt(KEY_LAST_RAM_FREED, 0); }
    public void setLastRamFreedMb(int mb) { sp.edit().putInt(KEY_LAST_RAM_FREED, mb).apply(); }

    public String getActiveGamePkg() { return sp.getString(KEY_ACTIVE_GAME_PKG, "global"); }
    public void setActiveGamePkg(String pkg) {
        sp.edit().putString(KEY_ACTIVE_GAME_PKG, (pkg == null || pkg.isEmpty()) ? "global" : pkg).commit();
    }
}
