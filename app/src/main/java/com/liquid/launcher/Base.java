package com.liquid.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.HashSet;
import java.util.Set;

/** Shared settings, dialogs, screen-lock check and simple screen building. */
public class Base extends Activity {
    private static final int AUTH = 77;
    private Runnable afterAuth;

    static final int[] ACCENTS = {0xFFFF6B61, 0xFF0A84FF, 0xFF30D158, 0xFFBF5AF2, 0xFFFF9F0A, 0xFFFF375F,
            0xFF32D7FF, 0xFFFFD60A, 0xFF40C8B0, 0xFF7D7AFF, 0xFF66E6C8, 0xFFB5F23A, 0xFFD4AF37, 0xFFFFFFFF};
    static final String[] ACCENT_NAMES = {"Red", "Blue", "Green", "Purple", "Orange", "Pink",
            "Cyan", "Yellow", "Teal", "Indigo", "Mint", "Lime", "Gold", "White"};

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    SharedPreferences prefs() { return getSharedPreferences("launcher", MODE_PRIVATE); }

    Set<String> set(String name) { return new HashSet<>(prefs().getStringSet(name, new HashSet<String>())); }

    void save(String name, Set<String> value) { prefs().edit().putStringSet(name, value).apply(); }

    int accent() {
        if (prefs().getBoolean("autoAccent", false)) return wallpaperAccent();
        return ACCENTS[prefs().getInt("accent", 0)];
    }

    static final String[] CONTROLS = {"Torch", "Wi-Fi", "Bluetooth", "Data", "Airplane", "Do not disturb",
            "Record", "Camera", "Previous", "Play / Pause", "Next", "Timer",
            "Alerts", "Assistant", "Settings"};

    static final String[][] TWI = {
            {"Good morning", "Maakye"}, {"Good afternoon", "Maaha"}, {"Good evening", "Maadwo"},
            {"Search", "Hwehw\u025B"}, {"Swipe up to unlock", "Twe k\u0254 soro na bue"},
            {"Clear all", "Pepa nyinaa"}, {"Today!", "\u0190nn\u025B!"}, {"Tomorrow", "\u0186kyena"},
            {"Now Playing", "Dwom a \u025Breb\u0254"}};

    /** The words in the chosen language; English when there is no translation. */
    String tr(String english) {
        return Lang.text(this, english);
    }

    static final String WHATS_NEW = "\u2022 Voice chat: tap MIC in a room\n"
            + "\u2022 Online rooms: play with a room code\n"
            + "\u2022 New dances, helmets, bags and outfits\n"
            + "\u2022 Rewards for your rank each month\n"
            + "\u2022 Pings, revives and sharing with your squad\n"
            + "\u2022 Build walls, ramps and cover\n"
            + "\u2022 Vehicles and airdrops on the map; clearer zone warnings\n"
            + "\u2022 Trucks and ATVs; vehicles can be wrecked and repaired\n"
            + "\u2022 Shoot from vehicles; climb over low things\n"
            + "\u2022 LMG, grips, big magazines, smoke grenades\n"
            + "\u2022 Better airdrops, hot zones, hiding in grass\n"
            + "\u2022 Recall towers bring back teammates\n"
            + "\u2022 Enemies drive and snipe; cars knock you down\n"
            + "\u2022 Shorter matches; ranks reset monthly\n"
            + "\u2022 Ranks from Bronze to God Like\n"
            + "\u2022 Squad matches fill your team\n"
            + "\u2022 Jeeps and motorbikes, with finishes\n"
            + "\u2022 Faces, hair, helmets, bags and parachutes\n"
            + "\u2022 New inventory and lobby display; emote wheel\n"
            + "\u2022 New island map with boats and swimming\n"
            + "\u2022 1 v 1 and 4 v 4 modes\n"
            + "\u2022 Shows who eliminated who, and with what\n"
            + "\u2022 Glacier and Fire weapon skins\n"
            + "\u2022 Spare guns on your back; arms down when empty handed\n"
            + "\u2022 Gentler enemies, longer matches, camera fixes";

    static final String HOW_TO = "\u2022 Hold an empty space to customise\n"
            + "\u2022 Swipe down to search, swipe up for the control centre\n"
            + "\u2022 Hold an app to move it or put it in a folder\n"
            + "\u2022 Hold a widget to move or resize it\n\n"
            + "To turn on more (all in Settings):\n"
            + "\u2022 Assistive Touch: needed for the right-edge tab, lock screen and app time limits\n"
            + "\u2022 Notification access: red dots\n"
            + "\u2022 Usage access for this app: screen time\n\n"
            + "If Android says a setting is restricted, open this app's App info, tap the three dots "
            + "and choose Allow restricted settings.\n\n"
            + "Keep your phone PIN switched on.";

    void howTo() {
        dialog().setTitle("How to use").setMessage(HOW_TO).setPositiveButton("Got it", null).show();
    }

    void whatsNew() {
        dialog().setTitle("What's new").setMessage(WHATS_NEW).setPositiveButton("Got it", null).show();
    }

    static final String[] CLOCKS = {"Modern", "Card", "Stacked", "Analog", "Neon ring", "Flip", "Words"};
    static final String[] FONTS = {"Default", "Serif", "Casual", "Typewriter", "Handwriting"};

    android.graphics.Typeface font() {
        String[] families = {"sans-serif", "serif", "casual", "monospace", "cursive"};
        return android.graphics.Typeface.create(families[prefs().getInt("font", 0)],
                android.graphics.Typeface.NORMAL);
    }
    static final String[] THEMES = {"Auto day and night", "Follow phone", "Light", "Dark"};

    /** True while the phone's own battery saver is on. */
    boolean saver() {
        android.os.PowerManager power = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        return power.isPowerSaveMode();
    }

    /** Fewer effects, when the phone is saving battery or Lite mode is on. */
    boolean quiet() {
        return saver() || prefs().getBoolean("lite", false);
    }

    static final String[] EFFECTS = {"Auto", "Snow", "Bubbles", "Rain", "Leaves", "Fireworks", "Off", "Aurora"};

    /** The effect to draw now, as an EffectView kind; 0 for none. */
    int effect() {
        if (quiet()) return 0;
        int choice = prefs().getInt("effect", 0);
        if (choice == 6) return 0;
        if (choice > 0) return choice;
        java.util.Calendar now = java.util.Calendar.getInstance();
        int month = now.get(java.util.Calendar.MONTH), day = now.get(java.util.Calendar.DAY_OF_MONTH);
        if (month == java.util.Calendar.DECEMBER && day == 31
                || month == java.util.Calendar.JANUARY && day == 1) return EffectView.FIREWORKS;
        return month == java.util.Calendar.DECEMBER ? EffectView.SNOW : 0;
    }

    /** The strongest colour in the home wallpaper, worked out again only when it changes. */
    private int wallpaperAccent() {
        long stamp = Wallpaper.file(this).lastModified();
        if (prefs().getLong("wallStamp", -1) == stamp) return prefs().getInt("wallAccent", ACCENTS[1]);
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inSampleSize = 16;
        android.graphics.Bitmap photo = stamp != 0
                ? android.graphics.BitmapFactory.decodeFile(Wallpaper.file(this).getPath(), o)
                : android.graphics.BitmapFactory.decodeResource(getResources(), R.drawable.default_wall, o);
        int found = ACCENTS[1];
        if (photo != null) {
            float[] weight = new float[12], hue = new float[12], hsv = new float[3];
            for (int x = 0; x < 32; x++) {
                for (int y = 0; y < 32; y++) {
                    android.graphics.Color.colorToHSV(photo.getPixel(
                            x * photo.getWidth() / 32, y * photo.getHeight() / 32), hsv);
                    int slot = (int) (hsv[0] / 30) % 12;
                    float strength = hsv[1] * hsv[1] * hsv[2];
                    weight[slot] += strength;
                    hue[slot] += hsv[0] * strength;
                }
            }
            int best = 0;
            for (int i = 1; i < 12; i++) if (weight[i] > weight[best]) best = i;
            // A grey picture keeps the usual blue.
            if (weight[best] > 4) {
                found = android.graphics.Color.HSVToColor(new float[]{hue[best] / weight[best], .7f, 1});
            }
        }
        prefs().edit().putLong("wallStamp", stamp).putInt("wallAccent", found).apply();
        return found;
    }

    /** Offers to email the details after the launcher has stopped. */
    void offerCrashReport() {
        java.io.File file = App.crashFile(this);
        if (!file.exists()) return;
        String text = "";
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            byte[] bytes = new byte[3000];
            int n = in.read(bytes);
            if (n > 0) text = new String(bytes, 0, n, "UTF-8");
        } catch (Exception ignored) {}
        file.delete();
        if (text.isEmpty()) return;
        final String report = text;
        dialog().setTitle("Liquid Launcher stopped")
                .setMessage("Email the error details to the developer? You can read them before sending.")
                .setPositiveButton("Email report", (d, w) -> safeStart(new Intent(Intent.ACTION_SENDTO,
                        android.net.Uri.parse("mailto:" + WelcomeActivity.EMAIL
                                + "?subject=" + android.net.Uri.encode("Liquid Launcher crash")
                                + "&body=" + android.net.Uri.encode(report)))))
                .setNegativeButton("Not now", null)
                .show();
    }

    // King James Version.
    private static final String[][] VERSES = {
            {"The LORD is my shepherd; I shall not want.", "Psalm 23:1"},
            {"I can do all things through Christ which strengtheneth me.", "Philippians 4:13"},
            {"Trust in the LORD with all thine heart; and lean not unto thine own understanding.", "Proverbs 3:5"},
            {"God is our refuge and strength, a very present help in trouble.", "Psalm 46:1"},
            {"This is the day which the LORD hath made; we will rejoice and be glad in it.", "Psalm 118:24"},
            {"Thy word is a lamp unto my feet, and a light unto my path.", "Psalm 119:105"},
            {"Casting all your care upon him; for he careth for you.", "1 Peter 5:7"},
            {"Commit thy works unto the LORD, and thy thoughts shall be established.", "Proverbs 16:3"},
            {"Delight thyself also in the LORD; and he shall give thee the desires of thine heart.", "Psalm 37:4"},
            {"For with God nothing shall be impossible.", "Luke 1:37"},
            {"My help cometh from the LORD, which made heaven and earth.", "Psalm 121:2"}};

    String verse() {
        java.util.Calendar now = java.util.Calendar.getInstance();
        if (now.get(java.util.Calendar.MONTH) == java.util.Calendar.DECEMBER
                && now.get(java.util.Calendar.DAY_OF_MONTH) == 25) {
            return "For unto you is born this day in the city of David a Saviour, which is Christ the Lord."
                    + "\nLuke 2:11";
        }
        String[] v = VERSES[now.get(java.util.Calendar.DAY_OF_YEAR) % VERSES.length];
        return v[0] + "\n" + v[1];
    }

    /** The photos that take turns as the wallpaper, one a day. */
    java.io.File[] dailyPhotos() {
        java.io.File[] found = new java.io.File(getFilesDir(), "daily").listFiles();
        if (found == null) return new java.io.File[0];
        java.util.Arrays.sort(found);
        return found;
    }

    void stopDaily() {
        for (java.io.File photo : dailyPhotos()) photo.delete();
        prefs().edit().remove("dailyDay").apply();
    }

    /** Puts today's photo in place if it isn't there already. */
    void rotateWallpaper() {
        java.io.File[] photos = dailyPhotos();
        if (photos.length == 0) return;
        long now = System.currentTimeMillis();
        long day = (now + java.util.TimeZone.getDefault().getOffset(now)) / 86400000L;
        if (prefs().getLong("dailyDay", -1) == day) return;
        try (java.io.InputStream in = new java.io.FileInputStream(photos[(int) (day % photos.length)]);
             java.io.OutputStream out = new java.io.FileOutputStream(Wallpaper.file(this))) {
            byte[] buffer = new byte[16384];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            prefs().edit().putLong("dailyDay", day).apply();
        } catch (java.io.IOException ignored) {}
    }

    boolean tablet() {
        int choice = prefs().getInt("tablet", 0);
        return choice == 1 || choice == 0 && getResources().getConfiguration().smallestScreenWidthDp >= 600;
    }

    boolean dark() {
        int theme = prefs().getInt("theme", 0);
        if (theme == 2) return false;
        if (theme == 3) return true;
        // With battery saver on, take the phone's own choice instead of the clock.
        if (theme == 1 || saver()) {
            return (getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        }
        // Day from 6 in the morning until 6 in the evening.
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return hour < 6 || hour >= 18;
    }

    // Gives the status bar and navigation buttons colours that suit the screen.
    @SuppressWarnings("deprecation")
    void matchBars(int background) {
        android.view.Window window = getWindow();
        int flags = 0;
        window.setStatusBarColor(0xFF000000);
        window.setNavigationBarColor(0xFF000000);
        if (!dark() && Build.VERSION.SDK_INT >= 26) {
            window.setStatusBarColor(background);
            window.setNavigationBarColor(background);
            flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);
    }

    AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, dark()
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert) {
            @Override public AlertDialog show() {
                AlertDialog shown = super.show();
                if (shown.getWindow() != null) Lang.watch(shown.getWindow().getDecorView());
                return shown;
            }
        };
    }

    void toast(String s) { Toast.makeText(this, Lang.text(this, s), Toast.LENGTH_SHORT).show(); }

    void safeStart(Intent i) {
        try { startActivity(i); }
        catch (Exception e) { toast("Couldn't open that"); }
    }

    /** Runs the action only after the phone's own PIN, pattern or fingerprint check. */
    @SuppressWarnings("deprecation")
    void auth(Runnable action) {
        KeyguardManager k = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        Intent i = k.createConfirmDeviceCredentialIntent("Locked", "Confirm it's you");
        if (i == null) {
            toast("Set a screen lock on your phone first");
            return;
        }
        afterAuth = action;
        startActivityForResult(i, AUTH);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == AUTH) {
            if (result == RESULT_OK && afterAuth != null) afterAuth.run();
            afterAuth = null;
        }
    }

    int ink() { return dark() ? 0xFFFFFFFF : 0xFF111114; }

    GradientDrawable card(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    LinearLayout screen(String title) {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(44), dp(16), dp(32));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(dark() ? 0xFF000000 : 0xFFF2F2F7);
        scroll.addView(list);
        TextView heading = label(title, 30);
        heading.setPadding(dp(4), 0, 0, dp(12));
        list.addView(heading);
        setContentView(scroll);
        matchBars(dark() ? 0xFF000000 : 0xFFF2F2F7);
        return list;
    }

    TextView label(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(ink());
        return t;
    }

    TextView row(LinearLayout list, String s, View.OnClickListener click) {
        TextView t = label(s, 16);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(16), dp(15), dp(16), dp(15));
        t.setBackground(card(dark() ? 0xFF1C1C1E : 0xFFFFFFFF, 14));
        t.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(8);
        list.addView(t, lp);
        return t;
    }
}
