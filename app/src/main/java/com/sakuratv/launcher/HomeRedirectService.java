package com.sakuratv.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityEvent;

public final class HomeRedirectService extends AccessibilityService {
    private static final String STOCK_HOME_PACKAGE = "com.google.android.tvlauncher";
    private static final String STOCK_HOME_ACTIVITY = STOCK_HOME_PACKAGE + ".MainActivity";
    private static final long DUPLICATE_WINDOW_INTERVAL_MS = 400;

    private long lastRedirectAt = -DUPLICATE_WINDOW_INTERVAL_MS;

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || !TextUtils.equals(STOCK_HOME_PACKAGE, event.getPackageName())
                || !TextUtils.equals(STOCK_HOME_ACTIVITY, event.getClassName())) {
            return;
        }

        long now = SystemClock.elapsedRealtime();
        if (now - lastRedirectAt < DUPLICATE_WINDOW_INTERVAL_MS) return;
        lastRedirectAt = now;
        startActivity(new Intent(this, LauncherActivity.class)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
    }

    @Override public void onInterrupt() {}
}
