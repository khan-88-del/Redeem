package com.nexapad.app.core;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import java.util.List;
import java.util.Locale;

/**
 * Safe background RAM cleaner optimized for low-spec Android TVs and phones.
 * Strictly protects NEXAPAD itself, its active OverlayService process, the currently
 * launched game, system UI, home launchers, and input methods.
 */
public final class RamCleaner {
    public static final class RamStats {
        public final long totalBytes;
        public final long availBytes;
        public final long usedBytes;
        public final int usedPct;

        public RamStats(long totalBytes, long availBytes) {
            this.totalBytes = Math.max(1L, totalBytes);
            this.availBytes = Math.max(0L, availBytes);
            this.usedBytes = Math.max(0L, this.totalBytes - this.availBytes);
            this.usedPct = (int) Math.min(100, Math.round((this.usedBytes * 100.0) / this.totalBytes));
        }
    }

    public static final class CleanResult {
        public final int freedMb;
        public final int packagesSignaled;
        public final RamStats after;

        public CleanResult(int freedMb, int packagesSignaled, RamStats after) {
            this.freedMb = freedMb;
            this.packagesSignaled = packagesSignaled;
            this.after = after;
        }
    }

    private RamCleaner() {}

    public static RamStats readStats(Context ctx) {
        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        if (am != null) am.getMemoryInfo(mi);
        return new RamStats(mi.totalMem, mi.availMem);
    }

    public static CleanResult cleanBackgroundRam(Context ctx, String excludePkg) {
        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        PackageManager pm = ctx.getPackageManager();
        RamStats before = readStats(ctx);
        int signaled = 0;

        if (am != null && pm != null) {
            String selfPkg = ctx.getPackageName();
            String safeExclude = (excludePkg == null || "global".equals(excludePkg)) ? "" : excludePkg;
            try {
                List<ApplicationInfo> apps = pm.getInstalledApplications(0);
                for (ApplicationInfo info : apps) {
                    if (info == null || info.packageName == null) continue;
                    String pkg = info.packageName;
                    // Never kill NEXAPAD or any of its service/overlay processes
                    if (isProtectedPackage(pkg, info, selfPkg, safeExclude)) continue;
                    try {
                        am.killBackgroundProcesses(pkg);
                        signaled++;
                    } catch (Throwable ignored) {}
                }
            } catch (Throwable ignored) {}
        }

        try {
            System.gc();
        } catch (Throwable ignored) {}

        try { Thread.sleep(180L); } catch (InterruptedException ignored) {}

        RamStats after = readStats(ctx);
        long deltaBytes = Math.max(0L, after.availBytes - before.availBytes);
        int freedMb = (int) Math.round(deltaBytes / (1024.0 * 1024.0));
        return new CleanResult(freedMb, signaled, after);
    }

    private static boolean isProtectedPackage(String pkg, ApplicationInfo info, String selfPkg, String excludePkg) {
        if (pkg.equals(selfPkg) || pkg.startsWith(selfPkg + ":")) return true;
        if (!excludePkg.isEmpty() && pkg.equals(excludePkg)) return true;
        if ("android".equals(pkg)) return true;
        if ((info.flags & ApplicationInfo.FLAG_PERSISTENT) != 0) return true;

        String low = pkg.toLowerCase(Locale.US);
        boolean isSystem = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        if (isSystem) {
            if (low.startsWith("com.android.systemui")) return true;
            if (low.contains("inputmethod") || low.contains(".ime") || low.contains("gboard")) return true;
            if (low.contains("tvlauncher") || low.contains("launcherx") || low.contains("home")) return true;
            if (low.startsWith("com.google.android.gms")) return true;
            if (low.startsWith("com.android.providers.")) return true;
        }
        return false;
    }

    public static String formatMb(long bytes) {
        long mb = Math.round(bytes / (1024.0 * 1024.0));
        if (mb >= 1024) return String.format(Locale.US, "%.1f GB", mb / 1024.0);
        return mb + " MB";
    }
}
