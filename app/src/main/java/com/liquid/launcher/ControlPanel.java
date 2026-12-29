package com.liquid.launcher;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** The control centre, used on the home screen and over other apps. */
class ControlPanel {
    private static boolean torchOn;
    private final Base a;
    private final Runnable close;

    private ControlPanel(Base a, Runnable close) {
        this.a = a;
        this.close = close;
    }

    static GlassLayout build(Base a, Wallpaper wallpaper, Runnable close) {
        return new ControlPanel(a, close).make(wallpaper);
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        t.setShadowLayer(8, 0, 2, 0x99000000);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private GlassLayout make(Wallpaper wallpaper) {
        GlassLayout panel = new GlassLayout(a, wallpaper, 38);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(a.dp(14), a.dp(18), a.dp(14), a.dp(18));
        panel.setClickable(true);

        String[] glyphs = {"\u2600", "\u25E0", "\u2234", "\u21C5", "\u2708", "\u263E",
                "\u23FA", "\u25C9", "\u23EE", "\u23EF", "\u23ED", "\u23F1",
                "\u2709", "\u2726", "\u2699"};
        Set<String> chosen = a.prefs().getStringSet("controlActions", null);
        List<Integer> tiles = new ArrayList<>();
        for (int i = 0; i < Base.CONTROLS.length; i++) {
            if (chosen == null || chosen.contains(String.valueOf(i))) tiles.add(i);
        }
        tiles.add(16);
        tiles.add(15);
        LinearLayout row = null;
        for (int i = 0; i < (tiles.size() + 3) / 4 * 4; i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(a);
                panel.addView(row);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, a.dp(72), 1);
            lp.setMargins(a.dp(4), a.dp(4), a.dp(4), a.dp(4));
            if (i >= tiles.size()) {
                row.addView(new View(a), lp);
                continue;
            }
            final int which = tiles.get(i);
            TextView tile = text(which == 16 ? "\u270E\uFE0E\nEdit" : which == 15 ? "\u2715\uFE0E\nClose"
                    : glyphs[which] + "\uFE0E\n" + Base.CONTROLS[which], 12);
            tile.setLines(3);
            GradientDrawable glass = a.card(0x33FFFFFF, 22);
            glass.setStroke(a.dp(1), 0x66FFFFFF);
            tile.setBackground(glass);
            tile.setOnClickListener(v -> press(which));
            row.addView(tile, lp);
        }

        final AudioManager audio = (AudioManager) a.getSystemService(Base.AUDIO_SERVICE);
        if (a.prefs().getBoolean("controlVolume", true)) {
            panel.addView(text("Volume", 13));
            panel.addView(slider(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                    audio.getStreamVolume(AudioManager.STREAM_MUSIC),
                    value -> audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)));
        }
        if (!a.prefs().getBoolean("controlBright", true)) return panel;
        if (Build.VERSION.SDK_INT >= 23 && !Settings.System.canWrite(a)) {
            TextView allow = text("Tap to allow brightness control", 13);
            allow.setPadding(0, a.dp(12), 0, a.dp(4));
            allow.setOnClickListener(v -> a.safeStart(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + a.getPackageName()))));
            panel.addView(allow);
        } else {
            panel.addView(text("Brightness", 13));
            panel.addView(slider(255, Settings.System.getInt(a.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, 128), value -> {
                Settings.System.putInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                Settings.System.putInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS,
                        Math.max(5, value));
            }));
        }
        return panel;
    }

    private interface Change { void to(int value); }

    private SeekBar slider(int max, int value, Change change) {
        SeekBar bar = new SeekBar(a);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int v, boolean fromUser) {
                if (fromUser) change.to(v);
            }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        bar.setMinimumHeight(a.dp(40));
        return bar;
    }

    // Android only lets apps open the Wi-Fi, Bluetooth and similar switches, not flip them.
    private void press(int which) {
        if (which == 0) torch();
        else if (which == 1) {
            a.safeStart(new Intent(Build.VERSION.SDK_INT >= 29
                    ? "android.settings.panel.action.WIFI" : Settings.ACTION_WIFI_SETTINGS));
        } else if (which == 2) a.safeStart(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        else if (which == 3) a.safeStart(new Intent(Build.VERSION.SDK_INT >= 29
                ? "android.settings.panel.action.INTERNET_CONNECTIVITY" : Settings.ACTION_WIRELESS_SETTINGS));
        else if (which == 4) a.safeStart(new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS));
        else if (which == 5) a.safeStart(new Intent("android.settings.ZEN_MODE_SETTINGS"));
        else if (which == 6) {
            a.safeStart(new Intent(a, RecordNowActivity.class));
        } else if (which == 7) a.safeStart(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
        else if (which <= 10) {
            int key = which == 8 ? KeyEvent.KEYCODE_MEDIA_PREVIOUS
                    : which == 9 ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE : KeyEvent.KEYCODE_MEDIA_NEXT;
            AudioManager audio = (AudioManager) a.getSystemService(Base.AUDIO_SERVICE);
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        } else if (which == 11) a.safeStart(new Intent("android.intent.action.SHOW_TIMERS"));
        else if (which == 12) a.safeStart(new Intent(a, NotificationsActivity.class));
        else if (which == 13) a.safeStart(new Intent(a, AssistantActivity.class));
        else if (which == 14) a.safeStart(new Intent(Settings.ACTION_SETTINGS));
        else if (which == 16) a.safeStart(new Intent(a, SettingsActivity.class).putExtra("to", "control"));
        else close.run();
    }

    private void torch() {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            CameraManager camera = (CameraManager) a.getSystemService(Base.CAMERA_SERVICE);
            for (String id : camera.getCameraIdList()) {
                Boolean flash = camera.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) {
                    camera.setTorchMode(id, !torchOn);
                    torchOn = !torchOn;
                    return;
                }
            }
        } catch (Exception e) {
            a.toast("Couldn't use the torch");
        }
    }
}
