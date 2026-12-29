package com.nexapad.app;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.util.Log;

import com.nexapad.app.core.PrefsStore;
import com.nexapad.app.input.NexaWindowInputBridge;

import java.io.File;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.configuration.AppLifecycleCallback;
import top.niunaijun.blackbox.app.configuration.ClientConfiguration;

/**
 * NEXAPAD Application class wired directly to BlackBoxCore (Blacks-BlackBox).
 * Calls doAttachBaseContext() in attachBaseContext() and doCreate() in onCreate(),
 * and binds NexaWindowInputBridge inside virtualized game processes via AppLifecycleCallback.
 */
public final class NexaApp extends Application {
    public static final int DEFAULT_USER_ID = 0;
    private static final String TAG = "NexaApp";

    private static NexaApp sInstance;
    private PrefsStore prefs;
    private NexaWindowInputBridge inputBridge;
    private volatile String pendingStoragePkg = null;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        sInstance = this;

        BlackBoxCore.get().doAttachBaseContext(base, new ClientConfiguration() {
            @Override
            public String getHostPackageName() {
                return base.getPackageName();
            }

            @Override
            public boolean isEnableDaemonService() {
                return true;
            }

            @Override
            public boolean isEnableLauncherActivity() {
                return true;
            }

            @Override
            public boolean isHideRoot() {
                return false;
            }

            @Override
            public boolean requestInstallPackage(File file, int userId) {
                return false;
            }
        });

        BlackBoxCore.get().addAppLifecycleCallback(new AppLifecycleCallback() {
            @Override
            public boolean onStoragePermissionNeeded(String packageName, int userId) {
                pendingStoragePkg = packageName;
                return false;
            }

            @Override
            public void beforeApplicationOnCreate(String packageName, String processName,
                                                  Application application, int userId) {
                Log.i(TAG, "Starting virtualized app: " + packageName + " (" + processName + ") user=" + userId);
            }

            @Override
            public void onActivityResumed(Activity activity) {
                if (!BlackBoxCore.get().isBlackProcess() || activity == null) return;
                if (inputBridge == null) {
                    inputBridge = new NexaWindowInputBridge(activity.getApplicationContext());
                }
                inputBridge.attachActivity(activity);
            }

            @Override
            public void onActivityPaused(Activity activity) {
                if (inputBridge != null) {
                    inputBridge.detachActivity(activity);
                }
            }
        });
    }

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new PrefsStore(this);
        BlackBoxCore.get().doCreate();
    }

    public static NexaApp get() {
        return sInstance;
    }

    public PrefsStore getPrefs() {
        if (prefs == null) prefs = new PrefsStore(this);
        return prefs;
    }

    public String consumePendingStoragePkg() {
        String p = pendingStoragePkg;
        pendingStoragePkg = null;
        return p;
    }
}
