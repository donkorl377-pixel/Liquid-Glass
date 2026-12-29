package com.liquid.launcher;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Lets the launcher's own panel list notifications. Nothing is saved or sent anywhere. */
public class NotifyService extends NotificationListenerService {
    static NotifyService live;
    static Runnable changed, home;

    @Override public void onListenerConnected() { live = this; tell(); }
    @Override public void onListenerDisconnected() { live = null; tell(); }
    @Override public void onNotificationPosted(StatusBarNotification n) { tell(); }
    @Override public void onNotificationRemoved(StatusBarNotification n) { tell(); }

    private void tell() {
        if (changed != null) changed.run();
        if (home != null) home.run();
    }
}
