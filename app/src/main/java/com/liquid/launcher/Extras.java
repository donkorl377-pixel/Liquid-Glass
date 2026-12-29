package com.liquid.launcher;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.StatusBarNotification;
import android.app.Notification;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;
import org.json.JSONObject;

/** Notification counts, focus mode and the weather. */
class Extras {
    // ---- Notification dots ----

    /** How many real notifications each app has waiting. */
    static Map<String, Integer> counts(Base c) {
        Map<String, Integer> counts = new HashMap<>();
        NotifyService service = NotifyService.live;
        if (service == null || !c.prefs().getBoolean("dots", true)) return counts;
        try {
            for (StatusBarNotification n : service.getActiveNotifications()) {
                int flags = n.getNotification().flags;
                // Music players and downloads stay put; they aren't messages.
                if (!n.isClearable() || (flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                Integer had = counts.get(n.getPackageName());
                counts.put(n.getPackageName(), had == null ? 1 : had + 1);
            }
        } catch (Exception ignored) {}
        return counts;
    }

    // ---- Focus mode ----

    static boolean focusing(Base c) {
        return System.currentTimeMillis() < c.prefs().getLong("focusUntil", 0);
    }

    static boolean blocked(Base c, Apps.App app) {
        return focusing(c) && c.set("focusApps").contains(app.key());
    }

    static int minutesLeft(Base c) {
        return (int) Math.ceil((c.prefs().getLong("focusUntil", 0) - System.currentTimeMillis()) / 60000.0);
    }

    static void focusMenu(Base c, Runnable changed) {
        if (focusing(c)) {
            c.dialog().setTitle("Focus mode")
                    .setMessage(minutesLeft(c) + " minutes left.")
                    .setPositiveButton("Keep focusing", null)
                    .setNegativeButton("End now", (d, w) -> {
                        c.prefs().edit().remove("focusUntil").apply();
                        changed.run();
                    })
                    .show();
            return;
        }
        List<Apps.App> apps = new ArrayList<>();
        for (Apps.App a : Apps.load(c, false)) if (!a.pkg.equals(c.getPackageName())) apps.add(a);
        Set<String> chosen = c.set("focusApps");
        String[] names = new String[apps.size()];
        boolean[] ticks = new boolean[apps.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = apps.get(i).label;
            ticks[i] = chosen.contains(apps.get(i).key());
        }
        c.dialog().setTitle("Apps to pause")
                .setMultiChoiceItems(names, ticks, (d, i, on) -> {
                    if (on) chosen.add(apps.get(i).key());
                    else chosen.remove(apps.get(i).key());
                })
                .setPositiveButton("Next", (d, w) -> {
                    c.save("focusApps", chosen);
                    int[] minutes = {15, 30, 60, 120};
                    c.dialog().setTitle("Focus for how long?")
                            .setItems(new String[]{"15 minutes", "30 minutes", "1 hour", "2 hours"},
                                    (dialog, i) -> {
                                        c.prefs().edit().putLong("focusUntil",
                                                System.currentTimeMillis() + minutes[i] * 60000L).apply();
                                        changed.run();
                                    })
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---- Screen time and daily limits ----

    /** Milliseconds each app has been in front since midnight. */
    static Map<String, Long> usageToday(Context c) {
        Calendar day = Calendar.getInstance();
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        long now = System.currentTimeMillis();
        Map<String, Long> since = new HashMap<>(), total = new HashMap<>();
        try {
            UsageEvents events = ((UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE))
                    .queryEvents(day.getTimeInMillis(), now);
            UsageEvents.Event e = new UsageEvents.Event();
            while (events != null && events.hasNextEvent()) {
                events.getNextEvent(e);
                // 1 is "came to the front", 2 is "left it".
                if (e.getEventType() == 1) since.put(e.getPackageName(), e.getTimeStamp());
                else if (e.getEventType() == 2) add(total, since, e.getPackageName(), e.getTimeStamp());
            }
        } catch (Exception ignored) {}
        for (String open : new ArrayList<>(since.keySet())) add(total, since, open, now);
        return total;
    }

    private static void add(Map<String, Long> total, Map<String, Long> since, String app, long until) {
        Long from = since.remove(app);
        if (from == null) return;
        Long had = total.get(app);
        total.put(app, (had == null ? 0 : had) + until - from);
    }

    /** The daily limit in minutes, or 0 for none. */
    static int limit(Context c, String pkg) {
        return c.getSharedPreferences("launcher", Context.MODE_PRIVATE).getInt("limit_" + pkg, 0);
    }

    static boolean usedUp(Context c, String pkg) {
        int minutes = limit(c, pkg);
        if (minutes == 0) return false;
        Long used = usageToday(c).get(pkg);
        return used != null && used >= minutes * 60000L;
    }

    // ---- Weather (from Open-Meteo, for the town typed in Settings) ----

    static String weather(Base c) {
        if (c.prefs().getString("city", "").isEmpty()) return "";
        // Old readings are worse than none.
        if (System.currentTimeMillis() - c.prefs().getLong("weatherAt", 0) > 3 * 60 * 60 * 1000L) return "";
        return c.prefs().getString("weather", "");
    }

    private static boolean fetching;

    static void updateWeather(Base c, Runnable done) {
        String city = c.prefs().getString("city", "");
        if (city.isEmpty() || fetching
                || System.currentTimeMillis() - c.prefs().getLong("weatherAt", 0) < 30 * 60 * 1000L) return;
        fetching = true;
        new Thread(() -> {
            try {
                JSONObject place = read("https://geocoding-api.open-meteo.com/v1/search?count=1&name="
                        + Uri.encode(city)).getJSONArray("results").getJSONObject(0);
                JSONObject now = read("https://api.open-meteo.com/v1/forecast?current_weather=true&latitude="
                        + place.getDouble("latitude") + "&longitude=" + place.getDouble("longitude"))
                        .getJSONObject("current_weather");
                String words = Math.round(now.getDouble("temperature")) + "\u00B0C "
                        + sky(now.getInt("weathercode"));
                c.prefs().edit().putString("weather", words)
                        .putLong("weatherAt", System.currentTimeMillis()).apply();
                new Handler(Looper.getMainLooper()).post(done);
            } catch (Exception ignored) {
                // No connection or unknown town: try again next time.
            } finally {
                fetching = false;
            }
        }).start();
    }

    private static String sky(int code) {
        if (code == 0) return "Clear";
        if (code <= 3) return "Cloudy";
        if (code <= 48) return "Fog";
        if (code <= 67 || (code >= 80 && code <= 82)) return "Rain";
        if (code <= 77 || code <= 86) return "Snow";
        return "Storm";
    }

    private static JSONObject read(String address) throws Exception {
        HttpURLConnection link = (HttpURLConnection) new URL(address).openConnection();
        link.setConnectTimeout(10000);
        link.setReadTimeout(10000);
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        try (InputStream in = link.getInputStream()) {
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0; ) text.write(buffer, 0, n);
        } finally {
            link.disconnect();
        }
        return new JSONObject(text.toString("UTF-8"));
    }
}
