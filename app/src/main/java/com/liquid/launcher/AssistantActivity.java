package com.liquid.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A small offline helper that understands a fixed set of commands. */
public class AssistantActivity extends Base {
    private LinearLayout chat;
    private int position;
    private String text;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout list = screen("Assistant");
        EditText input = new EditText(this);
        input.setHint("Type a command");
        input.setTextColor(ink());
        input.setHintTextColor(0xFF8E8E93);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setOnEditorActionListener((v, action, event) -> {
            String s = input.getText().toString().trim();
            if (!s.isEmpty()) {
                input.setText("");
                say("You: " + s);
                say(answer(s));
            }
            return true;
        });
        list.addView(input);
        chat = new LinearLayout(this);
        chat.setOrientation(LinearLayout.VERTICAL);
        list.addView(chat);
        say("Try: open camera \u2022 call 0201234567 \u2022 timer 5 minutes \u2022 alarm 6:30 \u2022 "
                + "torch on \u2022 battery \u2022 time \u2022 12*(3+4) \u2022 search cheap phones");
    }

    // Newest messages appear at the top, next to the input box.
    private void say(String s) {
        TextView t = label(s, 15);
        t.setPadding(dp(14), dp(10), dp(14), dp(10));
        t.setBackground(card(dark() ? 0xFF1C1C1E : 0xFFFFFFFF, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        chat.addView(t, 0, lp);
    }

    private String answer(String raw) {
        String s = raw.toLowerCase(Locale.ROOT).trim();
        if (s.startsWith("open ")) {
            String name = s.substring(5).trim();
            for (Apps.App a : Apps.load(this, false)) {
                if (a.label.toLowerCase(Locale.ROOT).contains(name)) {
                    Apps.open(this, a);
                    return "Opening " + a.label;
                }
            }
            return "I couldn't find that app.";
        }
        if (s.startsWith("call ")) {
            safeStart(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(s.substring(5)))));
            return "Opening the dialler.";
        }
        if (s.startsWith("search ")) {
            safeStart(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/search?q=" + Uri.encode(raw.substring(7)))));
            return "Searching the web.";
        }
        Matcher timer = Pattern.compile("timer\\D*(\\d{1,4})").matcher(s);
        if (timer.find()) {
            int seconds = Integer.parseInt(timer.group(1)) * (s.contains("sec") ? 1 : 60);
            safeStart(new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds));
            return "Setting a timer.";
        }
        Matcher alarm = Pattern.compile("alarm\\D*(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").matcher(s);
        if (alarm.find()) {
            int h = Integer.parseInt(alarm.group(1));
            int m = alarm.group(2) == null ? 0 : Integer.parseInt(alarm.group(2));
            if ("pm".equals(alarm.group(3)) && h < 12) h += 12;
            if ("am".equals(alarm.group(3)) && h == 12) h = 0;
            if (h > 23 || m > 59) return "That isn't a valid time.";
            safeStart(new Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m));
            return "Setting an alarm.";
        }
        if (s.contains("torch") || s.contains("flashlight")) return torch(!s.contains("off"));
        if (s.contains("battery")) {
            Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            return b == null ? "Unknown" : "Battery is at " + b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) + "%.";
        }
        if (s.contains("time")) return new SimpleDateFormat("h:mm a", Locale.getDefault()).format(new Date());
        if (s.contains("date") || s.contains("day")) {
            return new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(new Date());
        }
        if (s.matches("[0-9+\\-*/(). x]+")) {
            try {
                text = s.replace(" ", "").replace('x', '*');
                position = 0;
                double value = sum();
                if (position != text.length() || Double.isInfinite(value) || Double.isNaN(value)) {
                    return "I can't work that out.";
                }
                return "= " + (value == Math.rint(value) && Math.abs(value) < 1e15
                        ? String.valueOf((long) value) : String.valueOf(value));
            } catch (Exception e) {
                return "I can't work that out.";
            }
        }
        return "I only know basic commands. Try \"search " + raw + "\".";
    }

    private String torch(boolean on) {
        if (Build.VERSION.SDK_INT < 23) return "Torch control needs Android 6 or newer.";
        try {
            CameraManager m = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            for (String id : m.getCameraIdList()) {
                Boolean flash = m.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) {
                    m.setTorchMode(id, on);
                    return on ? "Torch on." : "Torch off.";
                }
            }
        } catch (Exception e) {
            return "Couldn't use the torch.";
        }
        return "No torch found.";
    }

    private double sum() {
        double v = product();
        while (next('+') || next('-')) {
            char op = text.charAt(position - 1);
            double r = product();
            v = op == '+' ? v + r : v - r;
        }
        return v;
    }

    private double product() {
        double v = factor();
        while (next('*') || next('/')) {
            char op = text.charAt(position - 1);
            double r = factor();
            v = op == '*' ? v * r : v / r;
        }
        return v;
    }

    private double factor() {
        if (next('-')) return -factor();
        if (next('(')) {
            double v = sum();
            next(')');
            return v;
        }
        int start = position;
        while (position < text.length() && (Character.isDigit(text.charAt(position))
                || text.charAt(position) == '.')) position++;
        return Double.parseDouble(text.substring(start, position));
    }

    private boolean next(char c) {
        if (position < text.length() && text.charAt(position) == c) {
            position++;
            return true;
        }
        return false;
    }
}
