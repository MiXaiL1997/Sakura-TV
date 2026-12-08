package com.sakuratv.launcher;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import java.util.Arrays;
import java.util.Comparator;

public final class LauncherNotifications extends NotificationListenerService {
    // Both the service callbacks and the panel run on the main thread (Android 7+).
    private static LauncherNotifications connected;
    private static Runnable onChanged;

    static boolean hasAccess(Context context) {
        ComponentName service = new ComponentName(context, LauncherNotifications.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            return manager != null && manager.isNotificationListenerAccessGranted(service);
        }
        String enabled = Settings.Secure.getString(
                context.getContentResolver(), "enabled_notification_listeners");
        if (TextUtils.isEmpty(enabled)) return false;
        for (String item : enabled.split(":")) {
            if (service.equals(ComponentName.unflattenFromString(item))) return true;
        }
        return false;
    }

    static void reconnect(Context context) {
        if (connected == null && hasAccess(context)) {
            requestRebind(new ComponentName(context, LauncherNotifications.class));
        }
    }

    static StatusBarNotification[] active() {
        if (connected == null) return null;
        StatusBarNotification[] notifications = connected.getActiveNotifications();
        if (notifications == null) return null;
        Arrays.sort(notifications, Comparator.comparingLong(StatusBarNotification::getPostTime)
                .reversed());
        return notifications;
    }

    static void observe(Runnable listener) {
        onChanged = listener;
    }

    private static void dispatchChange() {
        if (onChanged != null) onChanged.run();
    }

    @Override public void onListenerConnected() {
        connected = this;
        dispatchChange();
    }

    @Override public void onListenerDisconnected() {
        if (connected != this) return;
        connected = null;
        dispatchChange();
    }

    @Override public void onDestroy() {
        super.onDestroy();
        onListenerDisconnected();
    }

    @Override public void onNotificationPosted(StatusBarNotification notification) {
        dispatchChange();
    }

    @Override public void onNotificationRemoved(StatusBarNotification notification) {
        dispatchChange();
    }
}
