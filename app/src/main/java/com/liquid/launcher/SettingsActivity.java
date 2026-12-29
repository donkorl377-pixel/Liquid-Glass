package com.liquid.launcher;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import java.io.*;
import java.util.*;

public class SettingsActivity extends Base {
    private static final int PICK = 1, PICK_VIDEO = 2, PICK_LOCK = 3, PICK_DAILY = 33, PICK_FRAME = 34;

    private LinearLayout page, group;
    private Wallpaper wallpaper;
    private View target;
    private ScrollView scroll;

    // Soft colours behind the glass: pale in light mode, deep in dark mode.
    private static final int[] LIGHT = {0xFFEAF0FF, 0xFFF7EEFF, 0xFF9DBBFF, 0xFFFFB3CF, 0xFF9FE8D4};
    private static final int[] DARK = {0xFF05060C, 0xFF0B0A16, 0xFF4338CA, 0xFF0E7490, 0xFF6D28D9};

    private void glassScreen() {
        int at = scroll == null ? 0 : scroll.getScrollY();
        wallpaper = new Wallpaper(this);
        wallpaper.colors = dark() ? DARK : LIGHT;
        wallpaper.dark = dark();
        wallpaper.glow = accent();
        wallpaper.style = prefs().getInt("glassStyle", 0);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(44), dp(16), dp(32));
        scroll = new ScrollView(this);
        scroll.addView(page);
        // The glass has to redraw as it moves over the background.
        scroll.getViewTreeObserver().addOnScrollChangedListener(wallpaper::redraw);
        TextView heading = label("Settings", 30);
        heading.setPadding(dp(4), 0, 0, dp(12));
        page.addView(heading);
        parts.clear();
        final android.widget.EditText find = new android.widget.EditText(this);
        find.setHint("Search settings");
        find.setSingleLine(true);
        find.setText(query);
        find.setTextColor(ink());
        find.setHintTextColor(0x99808088);
        find.setPadding(dp(16), dp(12), dp(16), dp(12));
        find.setBackground(card(dark() ? 0x40FFFFFF : 0xB3FFFFFF, 22));
        find.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                query = s.toString();
                filter();
            }
            public void afterTextChanged(android.text.Editable s) {}
        });
        page.addView(find);
        page.setFocusableInTouchMode(true);
        FrameLayout root = new FrameLayout(this);
        root.addView(wallpaper);
        root.addView(scroll);
        setContentView(root);
        matchBars(dark() ? 0xFF05060C : 0xFFEAF0FF);
        final ScrollView now = scroll;
        now.post(() -> now.scrollTo(0, at));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        render();
        // Jump straight to the part that was asked for.
        if (target != null) scroll.post(() -> scroll.post(() -> scroll.scrollTo(0, target.getTop() - dp(40))));
        if (state == null && getIntent().getBooleanExtra("pick", false)) pickPhoto();
    }

    private void render() {
        glassScreen();

        section("Appearance");
        choice("Language / Kasa / \u8A00\u8A9E", "lang", Lang.NAMES);
        item("Ready-made themes", "", this::pickTheme);
        item("Share my theme", "", this::shareTheme);
        item("Use a shared theme", "", this::pasteTheme);
        choice("Theme", "theme", THEMES);
        choice("Accent colour", "accent", ACCENT_NAMES);
        toggle("Accent from wallpaper", "autoAccent", prefs().getBoolean("autoAccent", false));
        toggle("Moving wallpaper", "motion", prefs().getBoolean("motion", true));
        item("Wallpaper photo", "", this::pickPhoto);
        int daily = dailyPhotos().length;
        item("Changing wallpaper (choose photos)", daily == 0 ? "" : daily + " photos", () -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            try { startActivityForResult(i, PICK_DAILY); }
            catch (ActivityNotFoundException e) { toast("No photo picker found"); }
        });
        if (daily > 0) item("Stop changing wallpaper", "", () -> {
            stopDaily();
            render();
        });
        item("Live wallpaper (video)", VideoBackground.file(this).exists() ? "On" : "", () -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("video/*");
            try { startActivityForResult(i, PICK_VIDEO); }
            catch (ActivityNotFoundException e) { toast("No video picker found"); }
        });
        toggle("Wallpaper sound", "videoSound", prefs().getBoolean("videoSound", true));
        item("Remove live wallpaper", "", () -> {
            VideoBackground.file(this).delete();
            render();
        });
        choice("Clock style", "clock", CLOCKS);
        choice("Font (home screen)", "font", FONTS);
        item("Use built-in wallpaper", "", () -> {
            VideoBackground.file(this).delete();
            Wallpaper.file(this).delete();
            stopDaily();
            toast("Built-in wallpaper applied");
        });

        section("Liquid effects");
        toggle("Ripple when you hold an icon", "fxRipple", prefs().getBoolean("fxRipple", true));
        toggle("Droplet folders", "fxFolder", prefs().getBoolean("fxFolder", true));
        toggle("Liquid edges when dragging", "fxEdge", prefs().getBoolean("fxEdge", true));
        toggle("Light follows the time of day", "fxLight", prefs().getBoolean("fxLight", true));
        toggle("Breathing glow", "fxBreathe", prefs().getBoolean("fxBreathe", true));

        section("Glass and motion");
        toggle("Lite mode (smoother, fewer effects)", "lite", prefs().getBoolean("lite", false));
        choice("Live effect", "effect", EFFECTS);
        toggle("Battery widget", "batteryWidget", prefs().getBoolean("batteryWidget", false));
        toggle("Music widget", "musicWidget", prefs().getBoolean("musicWidget", false));
        final File framed = new File(getFilesDir(), "frame.jpg");
        item("Photo widget (choose photo)", framed.exists() ? "On" : "", () -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
            try { startActivityForResult(i, PICK_FRAME); }
            catch (ActivityNotFoundException e) { toast("No photo picker found"); }
        });
        if (framed.exists()) item("Remove photo widget", "", () -> {
            framed.delete();
            prefs().edit().remove("frameStamp").apply();
            render();
        });
        choice("Tablet mode", "tablet", new String[]{"Automatic", "On", "Off"});
        choice("Dock style", "dockStyle", new String[]{"Floating", "Full width", "Hidden"});
        choice("Glass style", "glassStyle", new String[]{"Clear", "Frosted", "Smoke", "Tinted", "Rainbow"});
        choice("Page motion", "pages", new String[]{"Depth", "Cube", "Fade", "None"});

        section("Notifications");
        item("Notification panel", "", () -> safeStart(new Intent(this, NotificationsActivity.class)));

        section("Updates");
        item("Current version", version(), () -> {});
        item("Notification permission", "", () -> safeStart(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));

        section("Icons");
        toggle("Liquid glass", "glass", prefs().getBoolean("glass", true));
        toggle("Neon glow", "neon", prefs().getBoolean("neon", false));
        choice("App opening effect", "openEffect", new String[]{"Zoom", "Reveal", "Fade"});
        toggle("Tint with accent colour", "tint", prefs().getBoolean("tint", false));
        toggle("App names", "names", prefs().getBoolean("names", true));
        choice("Shape", "shape", new String[]{"Rounded", "Circle", "Square"});
        choice("Size", "size", new String[]{"Medium", "Small", "Large"});

        section("Gestures");
        choice("Swipe down", "down", new String[]{"Search", "Assistant", "Nothing", "Notifications"});
        choice("Swipe up", "swipeUp",
                new String[]{"Control centre", "Assistant", "Search", "Nothing", "Notifications"});
        section("Assistive Touch");
        if ("touch".equals(getIntent().getStringExtra("to"))) target = group;
        item("Assistive Touch", "", () -> dialog().setTitle("Assistive Touch")
                .setMessage("Turn on Liquid Launcher Assistive Touch in Accessibility (under Installed apps)."
                        + "\n\nIf Android says the setting is restricted: open this app's App info, "
                        + "tap the three dots, choose Allow restricted settings, then try again.")
                .setPositiveButton("Accessibility",
                        (d, w) -> safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNeutralButton("App info", (d, w) -> safeStart(new Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()))))
                .show());

        choice("Button size", "touchSize", new String[]{"Medium", "Small", "Large"});
        choice("Button colour", "touchColour", TouchService.COLOURS);
        choice("Idle visibility", "touchFade", new String[]{"Soft", "Faint", "Solid"});
        choice("Press and hold", "touchHold", new String[]{"Screenshot", "Lock", "Home", "Nothing"});
        choice("Buttons per row", "touchColumns", new String[]{"4", "3", "5"});
        item("Menu buttons", "", this::pickActions);

        section("Control centre");
        if ("control".equals(getIntent().getStringExtra("to"))) target = group;
        toggle("Open from any app (right edge)", "touchEdge", prefs().getBoolean("touchEdge", true));
        item("Choose buttons", "", this::pickControls);
        toggle("Volume slider", "controlVolume", prefs().getBoolean("controlVolume", true));
        toggle("Brightness slider", "controlBright", prefs().getBoolean("controlBright", true));

        section("Keyboard");
        item("1. Turn on Liquid Glass Keyboard", "",
                () -> safeStart(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        item("2. Choose your keyboard", "", () -> ((android.view.inputmethod.InputMethodManager)
                getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());

        section("Switch launcher");
        item("Use Liquid Launcher", "", this::chooseHome);
        item("Switch back to the phone's launcher", "", this::chooseHome);

        section("Setup");
        item("Phone setup checker", "", this::checkSetup);
        item("Run setup again", "", () -> safeStart(new Intent(this, WelcomeActivity.class)));

        section("Home screen");
        choice("Grid", "columns", new String[]{"4 columns", "5 columns", "3 columns"});
        choice("Double tap", "double", new String[]{"Lock screen", "Search", "Control centre", "Nothing"});
        item("Reset home screen to default", "", () -> dialog().setTitle("Reset home screen?")
                .setMessage("Icons, folders and the dock go back to how they started, and widgets are "
                        + "removed. Your apps and other settings stay.")
                .setPositiveButton("Reset", (d, w) -> resetHome())
                .setNegativeButton("Cancel", null)
                .show());
        item("Back up layout and settings", "", () -> safeStartForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "liquid-launcher-backup.json"), 31));
        item("Restore a backup", "", () -> auth(() -> safeStartForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), 32)));

        section("Lock screen");
        if ("lock".equals(getIntent().getStringExtra("to"))) target = group;
        toggle("Liquid glass lock screen", "lockScreen", prefs().getBoolean("lockScreen", false));
        item("Turn on Assistive Touch (needed)", "",
                () -> safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        toggle("Daily Bible verse", "lockVerse", prefs().getBoolean("lockVerse", false));
        choice("Lock wallpaper", "lockBack",
                new String[]{"Pastel waves", "My wallpaper", "My wallpaper, darkened", "Lock screen photo",
                        "Sunset", "Ocean", "Aurora", "Midnight"});
        item("Choose lock screen photo", "", () -> {
            try {
                startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), PICK_LOCK);
            } catch (ActivityNotFoundException e) { toast("No photo picker found"); }
        });
        item("Countdown", prefs().getString("countName", ""), this::pickCountdown);
        toggle("Charging ring", "lockCharge", prefs().getBoolean("lockCharge", true));
        toggle("Show greeting", "lockGreet", prefs().getBoolean("lockGreet", true));
        item("Own greeting words", prefs().getString("lockText", ""), this::pickGreeting);
        toggle("Show notifications", "lockNotes", prefs().getBoolean("lockNotes", true));
        toggle("Show music bar", "lockMedia", prefs().getBoolean("lockMedia", true));
        toggle("Torch button", "lockTorch", prefs().getBoolean("lockTorch", true));
        toggle("Camera button", "lockCamera", prefs().getBoolean("lockCamera", true));
        choice("Lock clock style", "lockFace",
                new String[]{"Glass digits", "Tall digits", "Glass card", "Stacked", "Analog", "Neon ring",
                        "Stacked glass", "Minimal left", "Neon glow", "Words", "Flip", "Big bold"});
        choice("Lock clock colour", "lockColour", new String[]{"White", "Accent", "Gold", "Cyan", "Pink"});
        choice("Lock clock font", "lockFont", new String[]{"Bold", "Thin", "Medium", "Serif"});
        choice("Lock clock size", "lockSize", new String[]{"Large", "Medium", "Extra large"});
        toggle("Dim clock while charging", "nightClock", prefs().getBoolean("nightClock", false));
        item("Preview lock screen", "", () -> safeStart(new Intent(this, LockActivity.class)));

        section("Extras");
        toggle("Edge glow for new notifications", "edgeGlow", prefs().getBoolean("edgeGlow", false));
        toggle("Water-drop typing sounds in Search", "dropSound", prefs().getBoolean("dropSound", false));
        toggle("Notification dots", "dots", prefs().getBoolean("dots", true));
        item("Notification access (for dots)", "", () -> safeStart(
                new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")));
        item("Weather town", prefs().getString("city", ""), this::pickCity);
        item("Focus mode", Extras.focusing(this) ? "On" : "", () -> Extras.focusMenu(this, this::render));
        item("Screen time", "", () -> safeStart(new Intent(this, ScreenTimeActivity.class)));

        section("Voice");
        toggle("Voice messages", "voice", prefs().getBoolean("voice", true));
        item("Play welcome message", "", () -> Voice.say(this, Voice.WELCOME, true));

        section("Privacy");
        item("Storage access", "", () -> {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(new String[]{"android.permission.READ_MEDIA_IMAGES",
                        "android.permission.READ_MEDIA_VIDEO"}, 4);
            } else if (Build.VERSION.SDK_INT >= 23) {
                requestPermissions(new String[]{"android.permission.READ_EXTERNAL_STORAGE"}, 4);
            } else toast("Already allowed");
        });
        item("App lock", set("locked").size() + " apps", () -> auth(() -> pick("Lock these apps", "locked")));
        item("Hidden apps", set("hidden").size() + " apps", () -> auth(() -> pick("Hide these apps", "hidden")));

        section("About");
        item("How to use", "", this::howTo);
        item("What's new", "", this::whatsNew);
        item("Developer", WelcomeActivity.DEVELOPER, () -> {});
        item("Report an issue", "", () -> safeStart(new Intent(Intent.ACTION_SENDTO,
                Uri.parse("mailto:" + WelcomeActivity.EMAIL + "?subject=Liquid%20Launcher%20issue"))));
        item("Email", WelcomeActivity.EMAIL, () -> {});

        section("System");
        item("Default launcher", "", () -> safeStart(new Intent(Build.VERSION.SDK_INT >= 24
                ? Settings.ACTION_HOME_SETTINGS : Settings.ACTION_SETTINGS)));
        // Open the category that was asked for.
        for (Part part : parts) if (part.group == target) opened.add(part.name);
        filter();
    }

    private void resetHome() {
        android.appwidget.AppWidgetHost host =
                new android.appwidget.AppWidgetHost(getApplicationContext(), 1024);
        android.content.SharedPreferences.Editor edit = prefs().edit();
        for (String id : prefs().getString("widgets", "").split(",")) {
            if (!id.isEmpty()) host.deleteAppWidgetId(Integer.parseInt(id));
        }
        for (String key : prefs().getAll().keySet()) if (key.startsWith("wpos_")) edit.remove(key);
        edit.remove("grouped2").remove("minPages").remove("order").remove("dock").remove("googled").remove("widgets").apply();
        toast("Home screen reset");
    }

    private void saveLockPhoto(Uri from) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(from)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / sample > 2048) sample *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = sample;
            Bitmap b;
            try (InputStream in = getContentResolver().openInputStream(from)) {
                b = BitmapFactory.decodeStream(in, null, o);
            }
            if (b == null) throw new IOException("Not an image");
            try (OutputStream out = new FileOutputStream(new File(getFilesDir(), "lockwall.jpg"))) {
                b.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            prefs().edit().putInt("lockBack", 3).apply();
            render();
        } catch (Exception e) {
            toast("Couldn't load that photo");
        }
    }

    private void pickGreeting() {
        final android.widget.EditText box = new android.widget.EditText(this);
        box.setSingleLine(true);
        box.setHint("Leave empty for Good morning");
        box.setText(prefs().getString("lockText", ""));
        dialog().setTitle("Greeting words").setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    prefs().edit().putString("lockText", box.getText().toString().trim()).apply();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // Each row: dark mode, accent, glass style, home clock, lock clock, lock colour, tint.
    private void pickTheme() {
        String[] names = {"Pastel Dawn", "Obsidian Night", "Emerald Glass", "Rose Gold", "Ocean Frost",
                "Christmas", "Ghana Independence", "Valentine", "Easter"};
        int[][] looks = {
                {2, 5, 0, 0, 0, 0, 0},
                {3, 9, 2, 4, 5, 3, 0},
                {3, 10, 3, 1, 0, 1, 1},
                {2, 12, 1, 3, 1, 2, 0},
                {0, 6, 1, 2, 3, 3, 0},
                {3, 0, 2, 0, 0, 0, 0},
                {0, 12, 4, 5, 0, 0, 0},
                {2, 5, 3, 0, 0, 0, 0},
                {2, 10, 1, 6, 0, 0, 0}};
        // The live effect that goes with each seasonal theme; 0 is Auto.
        int[] effects = {0, 0, 0, 0, 0, 1, 5, 2, 4};
        dialog().setTitle("Choose a theme").setItems(names, (d, i) -> {
            int[] t = looks[i];
            prefs().edit().putBoolean("autoAccent", false).putInt("theme", t[0]).putInt("accent", t[1]).putInt("glassStyle", t[2])
                    .putInt("clock", t[3]).putInt("lockFace", t[4]).putInt("lockColour", t[5])
                    .putBoolean("tint", t[6] == 1).putInt("effect", effects[i]).apply();
            toast(names[i] + " applied");
            render();
        }).show();
    }

    private void pickCountdown() {
        final android.widget.EditText box = new android.widget.EditText(this);
        box.setSingleLine(true);
        box.setHint("For example, Christmas");
        box.setText(prefs().getString("countName", ""));
        dialog().setTitle("Count down to").setView(box)
                .setPositiveButton("Choose date", (d, w) -> {
                    String name = box.getText().toString().trim();
                    java.util.Calendar now = java.util.Calendar.getInstance();
                    new android.app.DatePickerDialog(this, (picker, year, month, day) -> {
                        java.util.Calendar at = java.util.Calendar.getInstance();
                        at.set(year, month, day, 12, 0, 0);
                        prefs().edit().putString("countName", name)
                                .putLong("countDay", at.getTimeInMillis()).apply();
                        render();
                    }, now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH),
                            now.get(java.util.Calendar.DAY_OF_MONTH)).show();
                })
                .setNeutralButton("Remove", (d, w) -> {
                    prefs().edit().remove("countName").remove("countDay").apply();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickCity() {
        final android.widget.EditText box = new android.widget.EditText(this);
        box.setSingleLine(true);
        box.setHint("For example, Kumasi");
        box.setText(prefs().getString("city", ""));
        dialog().setTitle("Weather town")
                .setMessage("The name is sent to open-meteo.com to get the weather.")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    prefs().edit().putString("city", box.getText().toString().trim())
                            .remove("weather").remove("weatherAt").apply();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickControls() {
        Set<String> saved = prefs().getStringSet("controlActions", null);
        Set<String> chosen = new HashSet<>();
        boolean[] ticks = new boolean[CONTROLS.length];
        for (int i = 0; i < CONTROLS.length; i++) {
            ticks[i] = saved == null || saved.contains(String.valueOf(i));
            if (ticks[i]) chosen.add(String.valueOf(i));
        }
        dialog().setTitle("Control centre buttons")
                .setMultiChoiceItems(CONTROLS, ticks, (d, i, on) -> {
                    if (on) chosen.add(String.valueOf(i));
                    else chosen.remove(String.valueOf(i));
                })
                .setPositiveButton("Save", (d, w) -> save("controlActions", chosen))
                .setNegativeButton("Cancel", null)
                .show();
    }

    @SuppressWarnings("deprecation")
    private String version() {
        try {
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName + " (build " + info.versionCode + ")";
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "Unknown";
        }
    }

    private void pickActions() {
        String[] names = TouchService.ACTIONS;
        Set<String> saved = prefs().getStringSet("touchActions", null);
        Set<String> chosen = new HashSet<>();
        boolean[] ticks = new boolean[names.length];
        for (int i = 0; i < names.length; i++) {
            ticks[i] = saved == null || saved.contains(String.valueOf(i));
            if (ticks[i]) chosen.add(String.valueOf(i));
        }
        dialog().setTitle("Assistive Touch buttons")
                .setMultiChoiceItems(names, ticks, (d, i, on) -> {
                    if (on) chosen.add(String.valueOf(i));
                    else chosen.remove(String.valueOf(i));
                })
                .setPositiveButton("Save", (d, w) -> save("touchActions", chosen))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void safeStartForResult(Intent i, int code) {
        try { startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE), code); }
        catch (ActivityNotFoundException e) { toast("No file app found"); }
    }

    private void backup(Uri to) {
        try (OutputStream out = getContentResolver().openOutputStream(to)) {
            org.json.JSONObject all = new org.json.JSONObject();
            for (Map.Entry<String, ?> entry : prefs().getAll().entrySet()) {
                // Widget numbers only mean something on this installation.
                if (entry.getKey().equals("widgets")) continue;
                Object value = entry.getValue();
                if (value instanceof Set) value = new org.json.JSONArray((Set<?>) value);
                String type = value instanceof Boolean ? "b" : value instanceof Integer ? "i"
                        : value instanceof Long ? "l" : value instanceof String ? "s" : "a";
                all.put(type + ":" + entry.getKey(), value);
            }
            out.write(all.toString().getBytes("UTF-8"));
            toast("Backup saved");
        } catch (Exception e) {
            toast("Couldn't save the backup");
        }
    }

    private void restore(Uri from) {
        try (InputStream in = getContentResolver().openInputStream(from)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0; ) {
                bytes.write(buffer, 0, n);
                if (bytes.size() > 1000000) throw new IOException("Not a backup");
            }
            org.json.JSONObject all = new org.json.JSONObject(bytes.toString("UTF-8"));
            android.content.SharedPreferences.Editor edit = prefs().edit();
            for (Iterator<String> keys = all.keys(); keys.hasNext(); ) {
                String full = keys.next(), key = full.substring(2);
                char type = full.charAt(0);
                if (type == 'b') edit.putBoolean(key, all.getBoolean(full));
                else if (type == 'i') edit.putInt(key, all.getInt(full));
                else if (type == 'l') edit.putLong(key, all.getLong(full));
                else if (type == 's') edit.putString(key, all.getString(full));
                else {
                    org.json.JSONArray list = all.getJSONArray(full);
                    Set<String> values = new HashSet<>();
                    for (int i = 0; i < list.length(); i++) values.add(list.getString(i));
                    edit.putStringSet(key, values);
                }
            }
            edit.apply();
            toast("Backup restored");
            render();
        } catch (Exception e) {
            toast("That isn't a launcher backup");
        }
    }

    /** One category: its heading, its rows, and the names used by search. */
    private static class Part {
        String name;
        TextView heading;
        LinearLayout group;
        final List<View[]> rows = new ArrayList<>();
        final List<String> names = new ArrayList<>();
    }

    private final List<Part> parts = new ArrayList<>();
    private final Set<String> opened = new HashSet<>();
    private String query = "";

    private void section(String name) {
        Part part = new Part();
        part.name = name;
        part.heading = label(name, 17);
        part.heading.setPadding(dp(16), dp(14), dp(16), dp(14));
        part.heading.setBackground(card(dark() ? 0x40FFFFFF : 0x99FFFFFF, 20));
        part.heading.setOnClickListener(v -> {
            if (!opened.remove(part.name)) opened.add(part.name);
            filter();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        page.addView(part.heading, lp);
        group = new GlassLayout(this, wallpaper, 24);
        group.setOrientation(LinearLayout.VERTICAL);
        page.addView(group);
        part.group = group;
        parts.add(part);
    }

    // Shows the open categories, or whatever matches the search.
    private void filter() {
        String wanted = query.toLowerCase(Locale.getDefault()).trim();
        for (Part part : parts) {
            boolean whole = wanted.isEmpty() || part.name.toLowerCase(Locale.getDefault()).contains(wanted);
            boolean any = false;
            for (int i = 0; i < part.rows.size(); i++) {
                boolean match = whole || part.names.get(i).toLowerCase(Locale.getDefault()).contains(wanted);
                any |= match;
                for (View v : part.rows.get(i)) if (v != null) v.setVisibility(match ? View.VISIBLE : View.GONE);
            }
            boolean open = wanted.isEmpty() ? opened.contains(part.name) : any;
            part.group.setVisibility(open ? View.VISIBLE : View.GONE);
            part.heading.setVisibility(wanted.isEmpty() || any ? View.VISIBLE : View.GONE);
            part.heading.setText((open ? "\u25BE  " : "\u25B8  ") + part.name);
        }
        wallpaper.post(wallpaper::redraw);
    }

    private LinearLayout line(String name) {
        View rule = null;
        if (group.getChildCount() > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(0x33808080);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 1);
            lp.leftMargin = dp(16);
            group.addView(divider, lp);
            rule = divider;
        }
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(16), 0, dp(14), 0);
        line.setMinimumHeight(dp(52));
        line.addView(label(name, 16), new LinearLayout.LayoutParams(0, -2, 1));
        group.addView(line);
        Part part = parts.get(parts.size() - 1);
        part.rows.add(new View[]{rule, line});
        part.names.add(name);
        return line;
    }

    private void item(String name, String value, Runnable action) {
        LinearLayout line = line(name);
        TextView t = label(value + "  \u203A", 16);
        t.setTextColor(0xFF8E8E93);
        line.addView(t);
        line.setOnClickListener(v -> action.run());
    }

    private void toggle(String name, String key, boolean on) {
        LinearLayout line = line(name);
        Switch s = new Switch(new ContextThemeWrapper(this, dark()
                ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light));
        s.setChecked(on);
        s.setOnCheckedChangeListener((button, value) -> {
            prefs().edit().putBoolean(key, value).apply();
            // Dark mode changes this screen too.
            if (key.equals("dark")) render();
        });
        line.addView(s);
        line.setOnClickListener(v -> s.toggle());
    }

    private void choice(String name, String key, String[] options) {
        int current = prefs().getInt(key, 0);
        item(name, options[current], () -> dialog().setTitle(name)
                .setSingleChoiceItems(options, current, (d, which) -> {
                    prefs().edit().putInt(key, which).apply();
                    d.dismiss();
                    render();
                })
                .show());
    }

    private void pickPhoto() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
        try { startActivityForResult(i, PICK); }
        catch (ActivityNotFoundException e) { toast("No photo picker found"); }
    }

    private void pick(String title, String key) {
        List<Apps.App> apps = new ArrayList<>();
        for (Apps.App a : Apps.load(this, true)) if (!a.pkg.equals(getPackageName())) apps.add(a);
        Set<String> chosen = set(key);
        String[] names = new String[apps.size()];
        boolean[] ticks = new boolean[apps.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = apps.get(i).label;
            ticks[i] = chosen.contains(apps.get(i).key());
        }
        dialog().setTitle(title)
                .setMultiChoiceItems(names, ticks, (d, i, on) -> {
                    if (on) chosen.add(apps.get(i).key());
                    else chosen.remove(apps.get(i).key());
                })
                .setPositiveButton("Save", (d, w) -> {
                    save(key, chosen);
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        boolean ok = results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        toast(ok ? "Storage access allowed" : "Not allowed. You can change it in App info.");
    }

    // Copies the video in, and keeps its first frame for the glass to blur.
    private void saveVideo(Uri from) {
        toast("Adding live wallpaper...");
        new Thread(() -> {
            File temp = new File(getFilesDir(), "live.tmp");
            boolean ok = false;
            try (InputStream in = getContentResolver().openInputStream(from);
                 OutputStream out = new FileOutputStream(temp)) {
                byte[] buffer = new byte[65536];
                long total = 0;
                for (int n; (n = in.read(buffer)) > 0; ) {
                    total += n;
                    if (total > 150L * 1024 * 1024) throw new IOException("Too big");
                    out.write(buffer, 0, n);
                }
                ok = true;
            } catch (Exception e) {
                temp.delete();
            }
            if (ok) {
                android.media.MediaMetadataRetriever reader = new android.media.MediaMetadataRetriever();
                try {
                    reader.setDataSource(temp.getPath());
                    Bitmap frame = reader.getFrameAtTime(0);
                    if (frame == null) throw new IOException("Not a video");
                    try (OutputStream out = new FileOutputStream(Wallpaper.file(this))) {
                        frame.compress(Bitmap.CompressFormat.JPEG, 90, out);
                    }
                    ok = temp.renameTo(VideoBackground.file(this));
                } catch (Exception e) {
                    ok = false;
                } finally {
                    try { reader.release(); } catch (Exception ignored) {}
                }
            }
            boolean done = ok;
            runOnUiThread(() -> {
                if (done) stopDaily();
                toast(done ? "Live wallpaper set. Go to the home screen."
                        : "Couldn't use that video (150 MB limit)");
            });
        }).start();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if ((request == 31 || request == 32) && result == RESULT_OK && data != null && data.getData() != null) {
            if (request == 31) backup(data.getData());
            else restore(data.getData());
            return;
        }
        if (request == PICK_VIDEO && result == RESULT_OK && data != null && data.getData() != null) {
            saveVideo(data.getData());
            return;
        }
        if (request == PICK_LOCK && result == RESULT_OK && data != null && data.getData() != null) {
            saveLockPhoto(data.getData());
            return;
        }
        if (request == PICK_DAILY && result == RESULT_OK && data != null) {
            saveDaily(data);
            return;
        }
        if (request == PICK_FRAME && result == RESULT_OK && data != null && data.getData() != null) {
            saveFrame(data.getData());
            return;
        }
        if (request != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / sample > 2048) sample *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = sample;
            Bitmap b;
            try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                b = BitmapFactory.decodeStream(in, null, o);
            }
            if (b == null) throw new IOException("Not an image");
            try (OutputStream out = new FileOutputStream(Wallpaper.file(this))) {
                b.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            VideoBackground.file(this).delete();
            stopDaily();
            toast("Wallpaper changed");
        } catch (Exception e) {
            toast("Couldn't load that photo");
        }
    }

    // Shrinking several photos takes a moment, so it happens away from the screen.
    private void saveDaily(Intent data) {
        final List<Uri> chosen = new ArrayList<>();
        android.content.ClipData many = data.getClipData();
        if (many != null) {
            for (int i = 0; i < many.getItemCount() && chosen.size() < 10; i++) {
                chosen.add(many.getItemAt(i).getUri());
            }
        } else if (data.getData() != null) chosen.add(data.getData());
        if (chosen.size() < 2) {
            toast("Choose at least 2 photos. Press and hold one to select more.");
            return;
        }
        toast("Saving photos...");
        new Thread(() -> {
            File folder = new File(getFilesDir(), "daily");
            stopDaily();
            folder.mkdirs();
            int saved = 0;
            for (Uri uri : chosen) {
                try {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        BitmapFactory.decodeStream(in, null, o);
                    }
                    int sample = 1;
                    while (Math.max(o.outWidth, o.outHeight) / sample > 2048) sample *= 2;
                    o.inJustDecodeBounds = false;
                    o.inSampleSize = sample;
                    Bitmap b;
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        b = BitmapFactory.decodeStream(in, null, o);
                    }
                    if (b == null) continue;
                    try (OutputStream out = new FileOutputStream(new File(folder, saved + ".jpg"))) {
                        b.compress(Bitmap.CompressFormat.JPEG, 90, out);
                    }
                    b.recycle();
                    saved++;
                } catch (Exception | OutOfMemoryError ignored) {}
            }
            final int count = saved;
            runOnUiThread(() -> {
                if (count == 0) toast("Couldn't load those photos");
                else {
                    VideoBackground.file(this).delete();
                    prefs().edit().remove("dailyDay").apply();
                    rotateWallpaper();
                    toast("Wallpaper will change daily");
                }
                render();
            });
        }).start();
    }

    private void saveFrame(Uri from) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(from)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / sample > 1024) sample *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = sample;
            Bitmap b;
            try (InputStream in = getContentResolver().openInputStream(from)) {
                b = BitmapFactory.decodeStream(in, null, o);
            }
            if (b == null) throw new IOException("Not an image");
            try (OutputStream out = new FileOutputStream(new File(getFilesDir(), "frame.jpg"))) {
                b.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            // A new stamp makes the home screen redraw.
            prefs().edit().putLong("frameStamp", System.currentTimeMillis()).apply();
            toast("Photo added to the home screen");
            render();
        } catch (Exception e) {
            toast("Couldn't load that photo");
        }
    }

    private boolean listed(String setting) {
        String on = Settings.Secure.getString(getContentResolver(), setting);
        return on != null && on.contains(getPackageName() + "/");
    }

    @SuppressWarnings("deprecation")
    private boolean usageAllowed() {
        android.app.AppOpsManager ops = (android.app.AppOpsManager) getSystemService(APP_OPS_SERVICE);
        return ops.checkOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), getPackageName())
                == android.app.AppOpsManager.MODE_ALLOWED;
    }

    private void checkSetup() {
        List<String> names = new ArrayList<>();
        final List<Intent> fixes = new ArrayList<>();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        android.content.pm.ResolveInfo current = getPackageManager().resolveActivity(home,
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        Intent info = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()));

        check(names, fixes, current != null && getPackageName().equals(current.activityInfo.packageName),
                "Default home app", new Intent(Settings.ACTION_HOME_SETTINGS));
        check(names, fixes, listed("enabled_accessibility_services"),
                "Assistive Touch and lock screen", new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        check(names, fixes, listed("enabled_notification_listeners"), "Notification access",
                new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        check(names, fixes, usageAllowed(), "Usage access",
                new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        if (Build.VERSION.SDK_INT >= 23) {
            android.os.PowerManager power = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            check(names, fixes, power.isIgnoringBatteryOptimizations(getPackageName()),
                    "Unrestricted battery", new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            check(names, fixes, Settings.System.canWrite(this), "Brightness control",
                    new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
        names.add("\u2139\uFE0F App info (restricted settings)");
        fixes.add(info);
        String maker = Build.MANUFACTURER.toLowerCase(Locale.ROOT);
        if (maker.contains("huawei") || maker.contains("honor")) {
            names.add("\u2139\uFE0F Huawei: allow it under Battery, App launch");
            fixes.add(info);
        }
        dialog().setTitle("Phone setup")
                .setItems(names.toArray(new String[0]), (d, which) -> safeStart(fixes.get(which)))
                .setNegativeButton("Close", null)
                .show();
    }

    private void check(List<String> names, List<Intent> fixes, boolean on, String name, Intent fix) {
        names.add((on ? "\u2705 " : "\u274C ") + name);
        fixes.add(fix);
    }

    private static final String THEME_TAG = "LIQUIDTHEME:";
    // Each look setting with its number of choices, so a pasted theme can't break anything.
    private static final String[] LOOK = {"theme", "accent", "glassStyle", "clock", "lockFace", "lockColour",
            "font", "effect", "shape", "dockStyle"};
    private static final int[] LIMITS = {4, 14, 5, 7, 12, 5, 5, 8, 3, 3};
    private static final String[] SWITCHES = {"tint", "neon", "glass", "autoAccent"};

    private void shareTheme() {
        try {
            org.json.JSONObject look = new org.json.JSONObject();
            for (String key : LOOK) look.put(key, prefs().getInt(key, 0));
            for (String key : SWITCHES) look.put(key, prefs().getBoolean(key, key.equals("glass")));
            safeStart(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, THEME_TAG + look), "Share my theme"));
        } catch (org.json.JSONException e) {
            toast("Couldn't share the theme");
        }
    }

    private void pasteTheme() {
        final android.widget.EditText box = new android.widget.EditText(this);
        box.setHint("Paste the theme message here");
        dialog().setTitle("Use a shared theme").setView(box)
                .setPositiveButton("Apply", (d, w) -> applyTheme(box.getText().toString()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void applyTheme(String message) {
        try {
            int at = message.indexOf(THEME_TAG);
            if (at < 0) throw new org.json.JSONException("Not a theme");
            org.json.JSONObject look = new org.json.JSONObject(message.substring(at + THEME_TAG.length()).trim());
            android.content.SharedPreferences.Editor edit = prefs().edit();
            for (int i = 0; i < LOOK.length; i++) {
                int value = look.optInt(LOOK[i], 0);
                if (value >= 0 && value < LIMITS[i]) edit.putInt(LOOK[i], value);
            }
            for (String key : SWITCHES) edit.putBoolean(key, look.optBoolean(key, key.equals("glass")));
            edit.apply();
            toast("Theme applied");
            render();
        } catch (org.json.JSONException e) {
            toast("That isn't a launcher theme");
        }
    }

    // Android's own list of launchers, where either one can be picked.
    private void chooseHome() {
        toast("Pick the launcher you want");
        safeStart(new Intent(Settings.ACTION_HOME_SETTINGS));
    }
}
