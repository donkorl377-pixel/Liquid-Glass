package com.liquid.launcher;

import android.app.ActivityManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.*;

public class GamesActivity extends Base {
    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        LinearLayout list = screen("Game Space");
        Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level = battery == null ? 0 : battery.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
        float heat = battery == null ? 0 : battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(memory);
        TextView status = label("Battery " + level + "%   \u2022   " + heat + "\u00B0C   \u2022   "
                + memory.availMem / (1024 * 1024) + " MB RAM free", 14);
        status.setPadding(dp(4), 0, 0, dp(16));
        list.addView(status);

        for (Apps.App a : Apps.load(this, false)) {
            if (!a.game) continue;
            TextView r = row(list, a.label, v -> Apps.open(this, a));
            a.icon.setBounds(0, 0, dp(44), dp(44));
            r.setCompoundDrawables(a.icon, null, null, null);
            r.setCompoundDrawablePadding(dp(14));
        }
        row(list, "Play Glass Strike 3D", v -> startActivity(new Intent(this, Strike3DActivity.class)));
        row(list, "+ Add or remove games", v -> pick());
        row(list, "Do Not Disturb and sound settings",
                v -> safeStart(new Intent(Settings.ACTION_SOUND_SETTINGS)));
    }

    private void pick() {
        List<Apps.App> apps = new ArrayList<>();
        for (Apps.App a : Apps.load(this, false)) if (!a.pkg.equals(getPackageName())) apps.add(a);
        Set<String> chosen = set("games"), not = set("notgames");
        String[] names = new String[apps.size()];
        boolean[] ticks = new boolean[apps.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = apps.get(i).label;
            ticks[i] = apps.get(i).game;
        }
        dialog().setTitle("Your games")
                .setMultiChoiceItems(names, ticks, (d, i, on) -> {
                    String key = apps.get(i).key();
                    if (on) {
                        chosen.add(key);
                        not.remove(key);
                    } else {
                        chosen.remove(key);
                        not.add(key);
                    }
                })
                .setPositiveButton("Save", (d, w) -> {
                    save("games", chosen);
                    save("notgames", not);
                    render();
                })
                .show();
    }
}
