package com.liquid.launcher;

import android.app.AppOpsManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.*;

/** How long each app has been on screen today. */
public class ScreenTimeActivity extends Base {
    @Override
    protected void onResume() {
        super.onResume();
        LinearLayout list = screen("Screen time today");
        AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
        @SuppressWarnings("deprecation")
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), getPackageName());
        if (mode != AppOpsManager.MODE_ALLOWED) {
            TextView why = label("Allow usage access for Liquid Launcher to see your screen time. "
                    + "It stays on your phone.", 15);
            why.setPadding(dp(4), 0, 0, dp(16));
            list.addView(why);
            row(list, "Allow access", v -> safeStart(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
            return;
        }
        Map<String, Long> total = Extras.usageToday(this);
        Map<String, String> names = new HashMap<>();
        for (Apps.App a : Apps.load(this, true)) names.put(a.pkg, a.label);
        names.put(getPackageName(), "Liquid Launcher");
        List<Map.Entry<String, Long>> rows = new ArrayList<>(total.entrySet());
        Collections.sort(rows, (a, b) -> Long.compare(b.getValue(), a.getValue()));
        long all = 0;
        for (Map.Entry<String, Long> r : rows) if (names.containsKey(r.getKey())) all += r.getValue();
        row(list, "Total:  " + time(all), v -> {});
        TextView hint = label("Tap an app to set its daily limit. To stop an app while you're using it, "
                + "turn on Liquid Launcher Assistive Touch in Accessibility.", 13);
        hint.setPadding(dp(4), dp(4), dp(4), dp(10));
        list.addView(hint);
        row(list, "+ Limit another app", v -> chooseApp(names));
        for (String pkg : names.keySet()) {
            // Apps with a limit stay listed even before they are opened today.
            if (Extras.limit(this, pkg) > 0 && !total.containsKey(pkg)) rows.add(
                    new AbstractMap.SimpleEntry<>(pkg, 0L));
        }
        for (Map.Entry<String, Long> r : rows) {
            String pkg = r.getKey();
            int limit = Extras.limit(this, pkg);
            if (names.containsKey(pkg) && (r.getValue() >= 60000 || limit > 0)) {
                row(list, names.get(pkg) + "\n" + time(r.getValue())
                        + (limit > 0 ? "  of  " + time(limit * 60000L) : ""),
                        v -> chooseLimit(pkg, names.get(pkg)));
            }
        }
    }

    private void chooseLimit(String pkg, String name) {
        int[] minutes = {0, 15, 30, 60, 120, 180};
        dialog().setTitle("Daily limit for " + name)
                .setItems(new String[]{"No limit", "15 minutes", "30 minutes", "1 hour", "2 hours", "3 hours"},
                        (d, i) -> {
                            prefs().edit().putInt("limit_" + pkg, minutes[i]).apply();
                            onResume();
                        })
                .show();
    }

    private void chooseApp(Map<String, String> names) {
        List<String> apps = new ArrayList<>(names.keySet());
        apps.remove(getPackageName());
        Collections.sort(apps, (a, b) -> names.get(a).compareToIgnoreCase(names.get(b)));
        String[] labels = new String[apps.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = names.get(apps.get(i));
        dialog().setTitle("Limit which app?")
                .setItems(labels, (d, i) -> chooseLimit(apps.get(i), labels[i]))
                .show();
    }

    private static String time(long ms) {
        long minutes = ms / 60000;
        return minutes >= 60 ? minutes / 60 + " h " + minutes % 60 + " min" : minutes + " min";
    }
}
