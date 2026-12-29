package com.liquid.launcher;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.app.Notification;
import android.app.PendingIntent;
import android.service.notification.StatusBarNotification;
import java.io.File;
import java.util.*;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.provider.MediaStore;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/**
 * A liquid glass lock screen shown over the phone's own. Swiping up hands over to the phone's
 * PIN or fingerprint check, so security stays with Android.
 */
public class LockActivity extends Base {
    private LinearLayout page;
    private Wallpaper wallpaper;
    private float downY;
    private static boolean torchOn;

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0xFF000000);
    }

    private final BroadcastReceiver plug = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // The battery report catches up a moment after the cable does.
            getWindow().getDecorView().postDelayed(LockActivity.this::build, 600);
        }
    };

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(plug);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
        NotifyService.home = () -> runOnUiThread(this::build);
        Extras.updateWeather(this, this::build);
        IntentFilter cable = new IntentFilter(Intent.ACTION_POWER_CONNECTED);
        cable.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(plug, cable);
    }

    private TextView white(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(0xFFFFFFFF);
        t.setShadowLayer(8, 0, 2, 0x99000000);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private TextClock clock(String f24, String f12, int size) {
        TextClock t = new TextClock(this);
        t.setFormat24Hour(f24);
        t.setFormat12Hour(f12);
        t.setTextSize(size);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private static final int DARK_INK = 0xFF17171C, GREY_INK = 0xFF5C5C66;

    private GlassLayout glass(int radius, boolean pale) {
        GlassLayout g = new GlassLayout(this, wallpaper, radius);
        g.crisp = true;
        g.pale = pale;
        g.setGravity(Gravity.CENTER_VERTICAL);
        return g;
    }

    // A frosted bar: symbol, bold words, grey words, then any buttons.
    private GlassLayout bar(int icon, String bold, View detail, int top) {
        GlassLayout bar = glass(22, true);
        bar.setPadding(dp(14), dp(10), dp(10), dp(10));
        bar.setMinimumHeight(dp(60));
        LineIcon symbol = new LineIcon(this, icon, icon == LineIcon.NOTE ? 0xFFFFFFFF : GREY_INK);
        if (icon == LineIcon.NOTE) symbol.setBackground(card(0xFF9B93B8, 10));
        int size = icon == LineIcon.NOTE ? dp(38) : dp(24);
        bar.addView(symbol, new LinearLayout.LayoutParams(size, size));
        TextView words = new TextView(this);
        words.setText(bold);
        words.setTextSize(15);
        words.setTextColor(DARK_INK);
        words.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        words.setPadding(dp(12), 0, 0, 0);
        bar.addView(words, new LinearLayout.LayoutParams(-2, -2));
        bar.addView(detail, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top);
        page.addView(bar, lp);
        return bar;
    }

    private TextView grey(String s) {
        TextView t = new TextView(this);
        t.setText("  \u2022  " + s);
        t.setTextSize(15);
        t.setTextColor(GREY_INK);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    // The clock in the style chosen in Settings, with the date and weather under it.
    private void clockFace() {
        int style = prefs().getInt("lockFace", 0);
        int[] colours = {0xFFFFFFFF, accent(), 0xFFFFD77A, 0xFF7DE8FF, 0xFFFF9CC7};
        int colour = colours[prefs().getInt("lockColour", 0)];
        int choice = prefs().getInt("lockSize", 0);

        TextClock date = clock("EEEE, MMMM d", "EEEE, MMMM d", 21);
        date.setTextColor(colour);
        date.setShadowLayer(8, 0, 2, 0x66000000);
        if (style == 9 || style == 10) {
            // The word and flip clocks from the home screen.
            page.addView(new ClockView(this, style == 9 ? 6 : 5, colour),
                    new LinearLayout.LayoutParams(-1, dp(220)));
        } else if (style == 11) {
            TextClock hours = clock("HH", "h", 112), minutes = clock("mm", "mm", 112);
            for (TextClock part : new TextClock[]{hours, minutes}) {
                part.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
                part.setIncludeFontPadding(false);
                page.addView(part, new LinearLayout.LayoutParams(-1, -2));
            }
            hours.setTextColor(0xFFFFFFFF);
            minutes.setTextColor(colour == 0xFFFFFFFF ? accent() : colour);
        } else if (style == 6) {
            // Hours over minutes, both in glass.
            boolean day = android.text.format.DateFormat.is24HourFormat(this);
            for (String part : new String[]{day ? "HH" : "hh", "mm"}) {
                GlassClock half = new GlassClock(this, colour);
                half.format = part;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(170), dp(130));
                lp.gravity = Gravity.CENTER_HORIZONTAL;
                page.addView(half, lp);
            }
        } else if (style == 7 || style == 8) {
            TextClock big = clock("HH:mm", "h:mm", style == 7 ? 58 : 92);
            big.setTextColor(colour);
            big.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
            if (style == 7) {
                big.setGravity(Gravity.LEFT);
                date.setGravity(Gravity.LEFT);
            } else {
                int glow = colour == 0xFFFFFFFF ? accent() : colour;
                big.setTextColor(0xFFFFFFFF);
                big.setShadowLayer(dp(14), 0, 0, glow);
            }
            page.addView(big, new LinearLayout.LayoutParams(-1, -2));
        } else if (style == 0) {
            int tall = choice == 1 ? 130 : choice == 2 ? 210 : 170;
            page.addView(new GlassClock(this, colour), new LinearLayout.LayoutParams(-1, dp(tall)));
        } else if (style >= 3) {
            page.addView(new ClockView(this, style - 1, colour), new LinearLayout.LayoutParams(-1, dp(220)));
        } else {
            String[] fonts = {"sans-serif", "sans-serif-thin", "sans-serif-medium", "serif"};
            int font = prefs().getInt("lockFont", 0);
            TextClock big = clock("HH:mm", "h:mm", choice == 1 ? 72 : choice == 2 ? 104 : 88);
            big.setTextColor(colour);
            big.setTypeface(Typeface.create(fonts[font], font == 0 ? Typeface.BOLD : Typeface.NORMAL));
            big.setShadowLayer(16, 0, 3, 0x66000000);
            if (style == 2) {
                LinearLayout box = new LinearLayout(this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.addView(big);
                card(box, 34, 0);
            } else page.addView(big, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-1, -2);
        under.topMargin = dp(10);
        page.addView(date, under);
        String weather = Extras.weather(this);
        if (!weather.isEmpty()) {
            page.addView(white(weather + "  \u2022  " + prefs().getString("city", ""), 17));
        }
    }

    // Shown while something is playing or Liquid Music is open.
    private void mediaBar() {
        final AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        MusicService music = MusicService.live;
        if (music == null && !audio.isMusicActive()) return;
        boolean own = music != null && MusicService.current >= 0
                && MusicService.current < MusicService.songs.size();
        GlassLayout bar = bar(LineIcon.NOTE, tr("Now Playing"),
                grey(own ? MusicService.songs.get(MusicService.current).title : "Music"), 24);
        int[] icons = {LineIcon.PLAY, LineIcon.NEXT};
        int[] codes = {KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_NEXT};
        String[] actions = {"toggle", "next"};
        for (int i = 0; i < 2; i++) {
            final int which = i;
            LineIcon key = new LineIcon(this, icons[i], DARK_INK);
            key.setContentDescription(i == 0 ? "Play or pause" : "Next");
            key.setOnClickListener(v -> {
                if (MusicService.live != null && !MusicService.songs.isEmpty()) {
                    Intent press = new Intent(this, MusicService.class).setAction(actions[which]);
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(press);
                    else startService(press);
                } else {
                    audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, codes[which]));
                    audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, codes[which]));
                }
            });
            bar.addView(key, new LinearLayout.LayoutParams(dp(44), dp(40)));
        }
    }

    private View round(int icon, String name, View.OnClickListener click) {
        GlassLayout g = glass(29, false);
        LineIcon symbol = new LineIcon(this, icon, 0xFFFFFFFF);
        symbol.setContentDescription(name);
        symbol.setOnClickListener(click);
        g.addView(symbol, new LinearLayout.LayoutParams(dp(58), dp(58)));
        g.setLayoutParams(new LinearLayout.LayoutParams(dp(58), dp(58)));
        return g;
    }

    private void bottomRow() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View lamp = round(LineIcon.TORCH, "Torch", v -> torch());
        row.addView(lamp);
        if (!prefs().getBoolean("lockTorch", true)) lamp.setVisibility(View.INVISIBLE);
        GlassLayout pill = glass(26, true);
        pill.setGravity(Gravity.CENTER);
        pill.addView(new LineIcon(this, LineIcon.LOCK, GREY_INK),
                new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView words = new TextView(this);
        words.setText("  " + tr("Swipe up to unlock"));
        words.setTextSize(14);
        words.setTextColor(GREY_INK);
        words.setSingleLine(true);
        pill.addView(words);
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(0, dp(52), 1);
        middle.setMargins(dp(14), 0, dp(14), 0);
        row.addView(pill, middle);
        View lens = round(LineIcon.CAMERA, "Camera",
                v -> safeStart(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE)));
        row.addView(lens);
        if (!prefs().getBoolean("lockCamera", true)) lens.setVisibility(View.INVISIBLE);
        page.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void torch() {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            CameraManager camera = (CameraManager) getSystemService(CAMERA_SERVICE);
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
            toast("Couldn't use the torch");
        }
    }

    private void card(View content, int radius, int top) {
        GlassLayout glass = glass(radius, false);
        glass.setOrientation(LinearLayout.VERTICAL);
        glass.setPadding(dp(18), dp(14), dp(18), dp(14));
        glass.addView(content, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top);
        page.addView(glass, lp);
    }

    private boolean woken;

    @Override
    protected void onStop() {
        super.onStop();
        woken = false;
    }

    // A dim clock on black, until the screen is touched.
    private boolean dimClock() {
        if (woken || !prefs().getBoolean("nightClock", false)) return false;
        Intent power = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (power == null || power.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0) return false;
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(64);
        time.setTextColor(0xFF6B6B75);
        time.setGravity(Gravity.CENTER);
        time.setBackgroundColor(0xFF000000);
        time.setOnClickListener(v -> {
            woken = true;
            build();
        });
        setContentView(time);
        return true;
    }

    private void build() {
        if (dimClock()) return;
        wallpaper = new Wallpaper(this);
        wallpaper.glow = accent();
        wallpaper.style = prefs().getInt("glassStyle", 0);
        int background = prefs().getInt("lockBack", 0);
        if (background == 0) {
            // Peach into sage into lavender.
            wallpaper.colors = new int[]{0xFFE9BCA8, 0xFFA7A3B8, 0xFFF4C3AC, 0xFFA8C2B8, 0xFFE8BBB0};
            wallpaper.waves = true;
        }
        wallpaper.dark = background == 2;
        if (background >= 4) {
            int[][] sets = {
                    {0xFF2B1055, 0xFFFF7E5F, 0xFFFEB47B, 0xFFFF5F6D, 0xFF7B2FF7},
                    {0xFF0B3C5D, 0xFF1CB5E0, 0xFF38BDF8, 0xFF2DD4BF, 0xFF1E3A8A},
                    {0xFF04111F, 0xFF0B2A2A, 0xFF34D399, 0xFF8B5CF6, 0xFF22D3EE},
                    {0xFF000000, 0xFF0A0A18, 0xFF312E81, 0xFF1E1B4B, 0xFF4C1D95}};
            wallpaper.colors = sets[background - 4];
            wallpaper.waves = true;
        }
        if (background == 3) wallpaper.photoFile = new File(getFilesDir(), "lockwall.jpg");
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int sides = dp(20);
        if (tablet()) sides = Math.max(sides, (getResources().getDisplayMetrics().widthPixels - dp(520)) / 2);
        page.setPadding(sides, dp(34), sides, dp(18));
        page.setFitsSystemWindows(true);

        clockFace();
        Intent power = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (prefs().getBoolean("lockCharge", true) && power != null
                && power.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) {
            int level = power.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(150), dp(150));
            size.gravity = Gravity.CENTER_HORIZONTAL;
            size.topMargin = dp(12);
            page.addView(new ChargeRing(this, level, accent(), !quiet()), size);
        }
        if (prefs().getBoolean("lockMedia", true)) mediaBar();

        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String greeting = tr(hour < 12 ? "Good morning" : hour < 17 ? "Good afternoon" : "Good evening");
        String special = prefs().getString(hour < 12 ? "greetMorning" : hour < 17 ? "greetNoon" : "greetEvening", "");
        if (!special.isEmpty()) greeting = special;
        String who = prefs().getString("greetName", "");
        if (!who.isEmpty()) greeting = greeting + ", " + who;
        TextClock time = clock("'  \u2022  'HH:mm", "'  \u2022  'h:mm a", 15);
        time.setTextColor(GREY_INK);
        time.setGravity(Gravity.LEFT);
        countdown();
        String own = prefs().getString("lockText", "");
        if (prefs().getBoolean("lockGreet", true)) {
            View hello = bar(LineIcon.SUN, own.isEmpty() ? greeting : own, time, 10);
            hello.setOnClickListener(v -> greetingMenu());
        }

        if (prefs().getBoolean("lockVerse", false)) {
            TextView daily = new TextView(this);
            daily.setText(verse());
            daily.setTextSize(14);
            daily.setTextColor(0xFFFFFFFF);
            daily.setShadowLayer(8, 0, 2, 0xB0000000);
            daily.setGravity(Gravity.CENTER);
            daily.setPadding(dp(8), dp(10), dp(8), dp(4));
            page.addView(daily);
        }
        // Every notification goes in its own list, which scrolls when there are many.
        LinearLayout outer = page, list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        if (prefs().getBoolean("lockNotes", true)) {
            page = list;
            notices();
            page = outer;
        }
        ScrollView scroll = new ScrollView(this) {
            @Override public boolean onTouchEvent(MotionEvent e) {
                // With nothing to scroll, a swipe here still unlocks.
                return (canScrollVertically(1) || canScrollVertically(-1)) && super.onTouchEvent(e);
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.addView(list);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        bottomRow();

        FrameLayout root = new FrameLayout(this) {
            private final Runnable hold = () -> {
                downY = -1;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                customiseLock();
            };
            @Override public boolean onTouchEvent(MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downY = e.getY();
                    postDelayed(hold, 700);
                } else if (e.getAction() != MotionEvent.ACTION_MOVE
                        || Math.abs(e.getY() - downY) > dp(12)) removeCallbacks(hold);
                if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
                else if (e.getAction() == MotionEvent.ACTION_UP && downY - e.getY() > dp(90)) slideAway();
                return true;
            }
        };
        root.addView(wallpaper);
        if (effect() != 0) root.addView(new EffectView(this, effect()));
        root.addView(page);
        setContentView(root);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    // The lock screen lifts away before Android asks for the PIN.
    private void slideAway() {
        if (quiet()) {
            unlock();
            return;
        }
        page.animate().translationY(-page.getHeight() / 3f).alpha(0).setDuration(200)
                .withEndAction(this::unlock).start();
    }

    private void settle() {
        if (page != null) page.animate().translationY(0).alpha(1).setDuration(150).start();
    }

    private void unlock() {
        unlockThen(() -> {});
    }

    // Android asks for the PIN, pattern or fingerprint itself; the launcher never sees it.
    @SuppressWarnings("deprecation")
    private void unlockThen(Runnable next) {
        KeyguardManager keys = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (!keys.isKeyguardLocked()) {
            next.run();
            finish();
        } else if (Build.VERSION.SDK_INT >= 26) {
            keys.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() {
                    next.run();
                    finish();
                }
                @Override public void onDismissCancelled() { settle(); }
                @Override public void onDismissError() { settle(); }
            });
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
            next.run();
            finish();
        }
    }

    // One bar for each app with something waiting; what the message says stays private.
    private void notices() {
        NotifyService service = NotifyService.live;
        if (service == null) return;
        Map<String, StatusBarNotification> newest = new LinkedHashMap<>();
        Map<String, Integer> count = new HashMap<>();
        Set<String> hidden = new HashSet<>();
        for (String key : set("hidden")) hidden.add(key.substring(0, Math.max(0, key.indexOf('/'))));
        try {
            for (StatusBarNotification n : service.getActiveNotifications()) {
                String app = n.getPackageName();
                if (!n.isClearable() || hidden.contains(app)
                        || (n.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                count.put(app, count.containsKey(app) ? count.get(app) + 1 : 1);
                StatusBarNotification had = newest.get(app);
                if (had == null || n.getPostTime() > had.getPostTime()) newest.put(app, n);
            }
        } catch (Exception ignored) {}
        if (!newest.isEmpty()) {
            TextView clear = white(tr("Clear all") + "  \u2715", 13);
            clear.setPadding(dp(14), dp(8), dp(14), dp(8));
            GlassLayout pill = glass(18, false);
            pill.addView(clear);
            clear.setOnClickListener(v -> {
                if (NotifyService.live != null) NotifyService.live.cancelAllNotifications();
            });
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-2, -2);
            at.gravity = Gravity.RIGHT;
            at.topMargin = dp(10);
            page.addView(pill, at);
        }
        for (final StatusBarNotification n : newest.values()) {
            String name = n.getPackageName();
            android.graphics.drawable.Drawable icon = null;
            try {
                name = getPackageManager().getApplicationLabel(
                        getPackageManager().getApplicationInfo(n.getPackageName(), 0)).toString();
                icon = getPackageManager().getApplicationIcon(n.getPackageName());
            } catch (Exception ignored) {}
            GlassLayout bar = bar(LineIcon.NOTE, name, grey(count.get(n.getPackageName()) + " new"), 10);
            if (icon != null) {
                ImageView picture = new ImageView(this);
                picture.setImageDrawable(icon);
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(38), dp(38));
                bar.removeViewAt(0);
                bar.addView(picture, 0, size);
            }
            swipeAway(bar, n.getPackageName());
            bar.setOnClickListener(v -> {
                boolean wasLocked = ((KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked();
                boolean secret = false;
                for (String key : set("locked")) secret |= key.startsWith(n.getPackageName() + "/");
                // Unlocking the phone already proves who you are; otherwise ask for a locked app.
                if (secret && !wasLocked) auth(() -> {
                    openNotice(n);
                    finish();
                });
                else unlockThen(() -> openNotice(n));
            });
        }
    }

    // Sliding a bar far enough to either side clears that app's notifications.
    @SuppressWarnings("ClickableViewAccessibility")
    private void swipeAway(View bar, String app) {
        final float[] from = new float[2];
        bar.setOnTouchListener((v, e) -> {
            float moved = e.getRawX() - from[0];
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                from[0] = e.getRawX();
            } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                v.setTranslationX(moved);
                v.setAlpha(1 - Math.min(.8f, Math.abs(moved) / v.getWidth()));
            } else {
                boolean up = e.getAction() == MotionEvent.ACTION_UP;
                if (up && Math.abs(moved) > v.getWidth() / 3f) clear(app);
                else if (up && Math.abs(moved) < dp(8)) v.performClick();
                v.animate().translationX(0).alpha(1).setDuration(150).start();
            }
            return true;
        });
    }

    private void clear(String app) {
        NotifyService service = NotifyService.live;
        if (service == null) return;
        try {
            for (StatusBarNotification n : service.getActiveNotifications()) {
                if (n.getPackageName().equals(app) && n.isClearable()) service.cancelNotification(n.getKey());
            }
        } catch (Exception e) {
            toast("Couldn't clear that");
        }
    }

    private void countdown() {
        long target = prefs().getLong("countDay", 0);
        if (target == 0) return;
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 12);
        long days = Math.round((target - today.getTimeInMillis()) / 86400000.0);
        if (days < 0) return;
        String name = prefs().getString("countName", "");
        bar(LineIcon.SUN, name.isEmpty() ? "Countdown" : name,
                grey(days == 0 ? tr("Today!") : days == 1 ? tr("Tomorrow") : days + " days to go"), 10);
    }

    private void openNotice(StatusBarNotification n) {
            try {
                PendingIntent target = n.getNotification().contentIntent;
                if (target == null) {
                    safeStart(getPackageManager().getLaunchIntentForPackage(n.getPackageName()));
                } else if (Build.VERSION.SDK_INT >= 34) {
                    android.app.ActivityOptions options = android.app.ActivityOptions.makeBasic();
                    options.setPendingIntentBackgroundActivityStartMode(
                            android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                    target.send(this, 0, null, null, null, null, options.toBundle());
                } else target.send();
            } catch (Exception e) {
                toast("Couldn't open that");
            }
    }

    // Only the swipe leaves this screen.
    @Override public void onBackPressed() {}

    private static final String[] LOCK_STYLES = {"Glass digits", "Tall digits", "Glass card", "Stacked",
            "Analog", "Neon ring", "Stacked glass", "Minimal left", "Neon glow", "Words", "Flip", "Big bold"};

    // Looks only, so it can be changed right on the lock screen.
    private void customiseLock() {
        String[] what = {"Clock style", "Clock colour", "Wallpaper", "Greeting", "All lock settings"};
        dialog().setTitle("Customise lock screen").setItems(what, (d, which) -> {
            if (which == 0) pickFor("lockFace", "Clock style", LOCK_STYLES);
            else if (which == 1) pickFor("lockColour", "Clock colour",
                    new String[]{"White", "Accent", "Gold", "Cyan", "Pink"});
            else if (which == 2) pickFor("lockBack", "Wallpaper", new String[]{"Pastel waves", "My wallpaper",
                    "My wallpaper, darkened", "Lock screen photo", "Sunset", "Ocean", "Aurora", "Midnight"});
            else if (which == 3) greetingMenu();
            else unlockThen(() -> safeStart(new Intent(this, SettingsActivity.class).putExtra("to", "lock")));
        }).show();
    }

    private void pickFor(String key, String title, String[] names) {
        dialog().setTitle(title).setSingleChoiceItems(names, prefs().getInt(key, 0), (d, which) -> {
            prefs().edit().putInt(key, which).apply();
            d.dismiss();
            build();
        }).show();
    }

    private void greetingMenu() {
        String[] what = {"Your name", "Morning words", "Afternoon words", "Evening words",
                "Same words all day", "Hide greeting"};
        String[] keys = {"greetName", "greetMorning", "greetNoon", "greetEvening", "lockText"};
        dialog().setTitle("Greeting").setItems(what, (d, which) -> {
            if (which == 5) {
                prefs().edit().putBoolean("lockGreet", false).apply();
                build();
                return;
            }
            final android.widget.EditText box = new android.widget.EditText(this);
            box.setSingleLine(true);
            box.setText(prefs().getString(keys[which], ""));
            box.setHint("Leave empty for the usual");
            dialog().setTitle(what[which]).setView(box)
                    .setPositiveButton("Save", (e, w) -> {
                        prefs().edit().putString(keys[which], box.getText().toString().trim()).apply();
                        build();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        }).show();
    }
}
