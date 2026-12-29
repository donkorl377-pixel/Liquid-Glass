package com.liquid.launcher;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.format.DateUtils;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.*;

/** All current notifications as a stack of glass cards. */
public class NotificationsActivity extends Base {
    @Override
    protected void onResume() {
        super.onResume();
        NotifyService.changed = this::render;
        render();
    }

    @Override
    protected void onPause() {
        NotifyService.changed = null;
        super.onPause();
    }

    private void render() {
        LinearLayout list = screen("Notifications");
        NotifyService service = NotifyService.live;
        if (service == null) {
            TextView why = label("Allow notification access for Liquid Launcher to show them here. "
                    + "They stay on your phone.\n\nIf it's blocked, open the launcher's App info, "
                    + "tap the three dots and choose Allow restricted settings.", 15);
            why.setPadding(dp(4), 0, 0, dp(16));
            list.addView(why);
            row(list, "Allow access", v -> safeStart(
                    new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")));
            return;
        }
        StatusBarNotification[] all;
        try { all = service.getActiveNotifications(); }
        catch (Exception e) { all = null; }
        List<StatusBarNotification> items = new ArrayList<>();
        Set<String> hidden = packages("hidden"), locked = packages("locked");
        if (all != null) {
            for (StatusBarNotification n : all) {
                boolean summary = (n.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0;
                if (!summary && !hidden.contains(n.getPackageName())) items.add(n);
            }
        }
        Collections.sort(items, (a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        if (items.isEmpty()) {
            list.addView(label("No notifications", 16));
            return;
        }
        row(list, "Clear all", v -> {
            if (NotifyService.live != null) NotifyService.live.cancelAllNotifications();
        });
        for (StatusBarNotification n : items) card(list, n, locked.contains(n.getPackageName()));
    }

    private Set<String> packages(String name) {
        Set<String> result = new HashSet<>();
        for (String key : set(name)) result.add(key.substring(0, Math.max(0, key.indexOf('/'))));
        return result;
    }

    private void card(LinearLayout list, StatusBarNotification n, boolean secret) {
        PackageManager pm = getPackageManager();
        String app = n.getPackageName();
        Drawable icon = null;
        try {
            app = pm.getApplicationLabel(pm.getApplicationInfo(n.getPackageName(), 0)).toString();
            icon = pm.getApplicationIcon(n.getPackageName());
        } catch (PackageManager.NameNotFoundException ignored) {}
        Bundle extras = n.getNotification().extras;
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence body = extras.getCharSequence(Notification.EXTRA_TEXT);
        String words = app + "  \u2022  " + DateUtils.getRelativeTimeSpanString(n.getPostTime())
                + (secret ? "\nLocked app"
                : (title == null ? "" : "\n" + title) + (body == null ? "" : "\n" + body));

        TextView t = row(list, words, v -> {
            Runnable open = () -> {
                PendingIntent target = n.getNotification().contentIntent;
                if (target == null) return;
                try { target.send(); }
                catch (PendingIntent.CanceledException e) { toast("Couldn't open that"); }
            };
            if (secret) auth(open);
            else open.run();
        });
        t.setTextSize(14);
        GradientDrawable glass = card(dark() ? 0xCC15151C : 0xE6FFFFFF, 24);
        glass.setStroke(dp(1), accent() & 0x99FFFFFF);
        t.setBackground(glass);
        if (icon != null) {
            icon.setBounds(0, 0, dp(38), dp(38));
            t.setCompoundDrawables(icon, null, null, null);
            t.setCompoundDrawablePadding(dp(12));
        }
        t.setOnLongClickListener(v -> {
            if (NotifyService.live != null) NotifyService.live.cancelNotification(n.getKey());
            return true;
        });
    }
}
