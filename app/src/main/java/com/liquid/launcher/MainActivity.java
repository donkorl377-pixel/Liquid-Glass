package com.liquid.launcher;

import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.*;
import android.view.animation.Animation;
import android.view.animation.OvershootInterpolator;
import android.view.animation.RotateAnimation;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;

public class MainActivity extends Base {
    /** One home-screen slot: a single app, or a folder when it has a name. */
    static class Item {
        String folder;
        final List<String> keys = new ArrayList<>();
        Item() {}
        Item(String key) { keys.add(key); }
        boolean gap; // an empty space left on purpose
    }

    private final List<Apps.App> apps = new ArrayList<>();
    private final Map<String, Apps.App> byKey = new HashMap<>();
    private final List<Apps.App> shown = new ArrayList<>();
    private final List<Item> items = new ArrayList<>();
    private final List<String> docked = new ArrayList<>();
    private Wallpaper wallpaper;
    private long lastTap;
    private AppWidgetHost host;
    private Spot dragSpot;
    private int pendingWidget = -1;
    private boolean torchOn;
    private VideoBackground video;
    private LinearLayout home;
    private FrameLayout root, controls;
    private GlassLayout drawer, dock, clockCard;
    private Pager pager;
    private TextView dots, pill, power;

    // Switches between day and night while the home screen is open.
    private final BroadcastReceiver minute = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent i) {
            if (!editing && !dragging && !look.equals(look())) refresh();
        }
    };

    private String charge = "";
    private BatteryView liquid;
    private int level;
    private boolean plugged;

    private void showStatus() {
        String weather = Extras.weather(this);
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String line = tr(hour < 12 ? "Good morning" : hour < 17 ? "Good afternoon" : "Good evening")
                + "  \u2022  " + charge;
        power.setText(weather.isEmpty() ? line : line + "  \u2022  " + weather);
    }

    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent i) {
            boolean charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            plugged = charging;
            level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
            if (liquid != null) liquid.set(level, plugged);
            charge = (charging ? "\u26A1 " : "Battery ") + level + "%";
            showStatus();
        }
    };
    private EditText search;
    private BaseAdapter adapter;
    private SensorManager sensors;
    private float restX, restY;
    private boolean haveRest, editing, dragging;
    private long lastFlip, wallpaperStamp;
    private String look = "", loaded = "";

    // Follow the phone's battery saver as soon as it is switched.
    private final BroadcastReceiver saving = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent i) {
            refresh();
            movePages();
        }
    };

    private final SensorEventListener tilt = new SensorEventListener() {
        public void onSensorChanged(SensorEvent e) {
            float x = e.values[0], y = e.values[1];
            if (!haveRest) { restX = x; restY = y; haveRest = true; }
            // The resting point drifts slowly, so any way of holding the phone works.
            restX += (x - restX) * 0.02f;
            restY += (y - restY) * 0.02f;
            wallpaper.shift(clamp((x - restX) / 3f), clamp((restY - y) / 3f));
        }
        public void onAccuracyChanged(Sensor s, int accuracy) {}
    };

    private static float clamp(float v) { return Math.max(-1, Math.min(1, v)); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        host = new AppWidgetHost(getApplicationContext(), 1024);
        if (state != null) pendingWidget = state.getInt("widget", -1);
        // Swiping down opens the glass notification panel unless something else is chosen.
        if (!prefs().contains("down")) prefs().edit().putInt("down", 3).apply();
        build();
        if (state == null && !prefs().getBoolean("welcomed", false)) {
            safeStart(new Intent(this, WelcomeActivity.class));
        }
    }

    private View tapped;

    /** True when this liquid effect is switched on. */
    private boolean fx(String name) {
        return prefs().getBoolean(name, true);
    }

    private void build() {
        // New views start empty and need filling.
        loaded = "";
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) window.setNavigationBarContrastEnforced(false);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        root = new FrameLayout(this);
        controls = null;
        wallpaper = new Wallpaper(this);
        wallpaper.dark = dark();
        wallpaper.glow = accent();
        wallpaper.style = prefs().getInt("glassStyle", 0);
        wallpaperStamp = Wallpaper.file(this).lastModified();
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        root.addView(wallpaper);
        video = null;
        if (VideoBackground.file(this).exists() && !quiet()) {
            video = new VideoBackground(this);
            root.addView(video);
            if (dark()) {
                View shade = new View(this);
                shade.setBackgroundColor(0x66000000);
                root.addView(shade);
            }
        }
        if (effect() != 0) root.addView(new EffectView(this, effect()));
        if (!quiet() && (fx("fxLight") || fx("fxBreathe"))) {
            root.addView(new LiquidFx.Light(this, fx("fxLight"), fx("fxBreathe")));
        }
        FrameLayout content = new FrameLayout(this);
        content.setFitsSystemWindows(true);
        root.addView(content);
        buildHome(content);
        buildDrawer(content);
        setContentView(root);
    }

    private void buildHome(FrameLayout parent) {
        home = new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);
        home.setPadding(0, dp(12), 0, dp(10));

        clockCard = new GlassLayout(this, wallpaper, 28);
        clockCard.setGravity(Gravity.CENTER);
        power = text("", 13);
        if (prefs().getInt("clock", 0) >= 2) {
            clockCard.bare = true;
            clockCard.addView(new ClockView(this, prefs().getInt("clock", 0), accent()),
                    new LinearLayout.LayoutParams(-1, -1));
        } else if (prefs().getInt("clock", 0) == 0) {
            clockCard.setOrientation(LinearLayout.VERTICAL);
            TextClock day = clock("EEEE", "EEEE", 13);
            day.setAllCaps(true);
            day.setLetterSpacing(.35f);
            clockCard.addView(day);
            TextClock big = clock("HH:mm", "h:mm", 72);
            big.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            big.setIncludeFontPadding(false);
            // White fading into the accent colour, top to bottom.
            big.getPaint().setShader(new android.graphics.LinearGradient(0, 0, 0, big.getTextSize(),
                    Color.WHITE, accent(), android.graphics.Shader.TileMode.CLAMP));
            clockCard.addView(big);
            clockCard.addView(clock("d MMMM yyyy", "d MMMM yyyy", 14));
            clockCard.addView(power);
        } else {
            LinearLayout date = new LinearLayout(this);
            date.setOrientation(LinearLayout.VERTICAL);
            TextClock weekday = clock("EEEE", "EEEE", 14);
            weekday.setTextColor(accent());
            date.addView(weekday);
            date.addView(clock("d", "d", 46));
            date.addView(clock("MMMM", "MMMM", 14));
            clockCard.addView(date, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout time = new LinearLayout(this);
            time.setOrientation(LinearLayout.VERTICAL);
            time.addView(clock("HH:mm", "h:mm", 50));
            time.addView(power);
            clockCard.addView(time, new LinearLayout.LayoutParams(0, -2, 1.4f));
        }

        pager = new Pager(this);
        pager.listener = new Pager.Listener() {
            public void onPage(int page) { drawDots(); }
            public void onScroll() {
                movePages();
                clockCard.invalidate();
            }
            public void onSwipeDown() { gesture(prefs().getInt("down", 0), 0); }
            public void onSwipeUp() {
                int choice = prefs().getInt("swipeUp", 0);
                if (editing || choice == 3) return;
                if (choice == 0) controlCentre();
                else if (choice == 2) openDrawer();
                else safeStart(new Intent(MainActivity.this,
                        choice == 1 ? AssistantActivity.class : NotificationsActivity.class));
            }
            public void onResize() { render(); }
        };
        home.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1));

        dots = text("", 10);
        dots.setPadding(0, dp(4), 0, dp(8));
        home.addView(dots, new LinearLayout.LayoutParams(-1, -2));

        GlassLayout pillBox = new GlassLayout(this, wallpaper, 18);
        pillBox.setPadding(dp(18), dp(7), dp(18), dp(7));
        pill = text("", 13);
        pillBox.addView(pill);
        pillBox.setOnClickListener(v -> {
            if (editing) {
                editing = false;
                render();
            } else openDrawer();
        });
        LinearLayout.LayoutParams pillSize = new LinearLayout.LayoutParams(-2, -2);
        pillSize.gravity = Gravity.CENTER_HORIZONTAL;
        pillSize.bottomMargin = dp(12);
        home.addView(pillBox, pillSize);

        dock = new GlassLayout(this, wallpaper, 34);
        dock.setPadding(dp(6), dp(14), dp(6), dp(14));
        dock.setMinimumHeight(dp(88));
        dock.setOnDragListener((v, e) -> {
            if (e.getLocalState() instanceof Integer) return false;
            if (e.getAction() == DragEvent.ACTION_DROP) dropOnDock((Item) e.getLocalState());
            return dragEvent(e);
        });
        LinearLayout.LayoutParams dockSize = new LinearLayout.LayoutParams(-1, -2);
        int dockStyle = prefs().getInt("dockStyle", 0);
        dockSize.leftMargin = dockSize.rightMargin = dockStyle == 1 ? 0 : dp(12);
        if (tablet() && dockStyle == 0) {
            dockSize.width = Math.min(dp(600), getResources().getDisplayMetrics().widthPixels - dp(24));
            dockSize.gravity = Gravity.CENTER_HORIZONTAL;
        }
        if (dockStyle == 2) dock.setVisibility(View.GONE);
        home.addView(dock, dockSize);
        home.setOnLongClickListener(v -> {
            customise();
            return true;
        });
        parent.addView(home);
    }

    // Choice 0 is each gesture's default: search when swiping down, assistant when swiping up.
    private void gesture(int choice, int direction) {
        if (editing || choice == 2) return;
        if (choice == 3) {
            safeStart(new Intent(this, NotificationsActivity.class));
            return;
        }
        boolean search = (direction == 0) == (choice == 0);
        if (search) openDrawer();
        else safeStart(new Intent(this, AssistantActivity.class));
    }

    private TextClock clock(String f24, String f12, int size) {
        TextClock t = new TextClock(this);
        t.setFormat24Hour(f24);
        t.setFormat12Hour(f12);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        t.setShadowLayer(8, 0, 2, 0x80000000);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(font());
        return t;
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        t.setShadowLayer(8, 0, 2, 0x99000000);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(font());
        return t;
    }

    // ---- Saved arrangement ----

    private void readLayout() {
        items.clear();
        docked.clear();
        Set<String> placed = new HashSet<>();
        for (String k : savedDock()) {
            if (byKey.containsKey(k) && placed.add(k) && docked.size() < 4) docked.add(k);
        }
        for (String line : prefs().getString("order", "").split("\n")) {
            if (line.isEmpty()) continue;
            if (line.equals("G")) {
                items.add(gap());
                continue;
            }
            String[] f = line.split("\t");
            Item item = new Item();
            int from = 0;
            if (f[0].equals("F") && f.length > 2) {
                item.folder = f[1];
                from = 2;
            }
            for (int i = from; i < f.length; i++) {
                // Hidden apps keep their place so they return to it when shown again.
                if ((byKey.containsKey(f[i]) || set("hidden").contains(f[i])) && placed.add(f[i])) {
                    item.keys.add(f[i]);
                }
            }
            if (!item.keys.isEmpty()) items.add(item);
        }
        Item google = googleFolder();
        for (Apps.App a : apps) {
            if (placed.contains(a.key())) continue;
            if (google != null && google(a.key())) google.keys.add(a.key());
            else items.add(new Item(a.key()));
        }
        if (!prefs().getBoolean("googled", false)) {
            List<String> googles = new ArrayList<>();
            for (Item item : items) for (String k : item.keys) if (google(k)) googles.add(k);
            if (group("Google", googles)) prefs().edit().putBoolean("googled", true).apply();
        }
        if (!prefs().getBoolean("grouped2", false)) {
            group("Launcher", own(Apps.SETTINGS, Apps.ASSISTANT, Apps.NOTICES, Apps.SCREENTIME, Apps.GAMES));
            group("Multimedia", own(Apps.MUSIC, Apps.RECORDER));
            prefs().edit().putBoolean("grouped2", true).apply();
        }
    }

    private Item googleFolder() {
        for (Item item : items) if ("Google".equals(item.folder)) return item;
        return null;
    }

    private boolean google(String key) {
        return key.startsWith("com.google.") || key.startsWith("com.android.chrome/")
                || key.startsWith("com.android.vending/");
    }

    // The launcher's own apps that are on the home screen.
    private List<String> own(String... names) {
        List<String> keys = new ArrayList<>();
        for (String name : names) {
            String key = getPackageName() + "/" + name;
            if (byKey.containsKey(key) && !docked.contains(key)) keys.add(key);
        }
        return keys;
    }

    // Done once, so apps you later drag out of a folder stay where you put them.
    private boolean group(String name, List<String> keys) {
        if (keys.size() < 2) return false;
        int at = 0;
        while (at < items.size() && Collections.disjoint(items.get(at).keys, keys)) at++;
        Item folder = null;
        for (Item item : items) if (name.equals(item.folder)) folder = item;
        if (folder == null) {
            folder = new Item();
            folder.folder = name;
            items.add(Math.min(at, items.size()), folder);
        }
        for (Item item : items) if (item != folder) item.keys.removeAll(keys);
        for (String k : keys) if (!folder.keys.contains(k)) folder.keys.add(k);
        for (Iterator<Item> i = items.iterator(); i.hasNext(); ) {
            Item item = i.next();
            if (item.keys.isEmpty() && !item.gap) i.remove();
        }
        return true;
    }

    private void saveLayout() {
        StringBuilder order = new StringBuilder();
        for (Item item : items) {
            if (item.gap) {
                order.append("G\n");
                continue;
            }
            if (item.keys.isEmpty()) continue;
            if (item.folder != null) order.append("F\t").append(item.folder).append('\t');
            order.append(TextUtils.join("\t", item.keys)).append('\n');
        }
        prefs().edit().putString("order", order.toString())
                .putString("dock", TextUtils.join("\n", docked)).apply();
    }

    private Intent smsIntent() {
        String pkg = Telephony.Sms.getDefaultSmsPackage(this);
        Intent i = pkg == null ? null : getPackageManager().getLaunchIntentForPackage(pkg);
        return i != null ? i : new Intent(Intent.ACTION_VIEW, Uri.parse("sms:"));
    }

    private List<String> savedDock() {
        String saved = prefs().getString("dock", null);
        List<String> keys = new ArrayList<>();
        if (saved != null) {
            for (String k : saved.split("\n")) if (!k.isEmpty()) keys.add(k);
            return keys;
        }
        Intent[] wanted = {
                new Intent(Intent.ACTION_DIAL),
                smsIntent(),
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
                new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        };
        for (Intent i : wanted) {
            ResolveInfo r = getPackageManager().resolveActivity(i, 0);
            if (r == null) continue;
            for (Apps.App a : apps) {
                if (a.pkg.equals(r.activityInfo.packageName) && !keys.contains(a.key())) {
                    keys.add(a.key());
                    break;
                }
            }
        }
        return keys;
    }

    // ---- Drawing the home pages ----

    private void loadApps() {
        apps.clear();
        byKey.clear();
        for (Apps.App a : Apps.load(this, false)) if (!a.game) apps.add(a);
        for (Apps.App a : apps) byKey.put(a.key(), a);
        readLayout();
        saveLayout();
        filter();
        render();
    }

    // Heights for small, medium and large.
    private static final int[] BATTERY = {64, 64, 110}, MUSIC = {56, 72, 110}, PHOTO = {130, 180, 260};

    private int size(String key) {
        return Math.max(0, Math.min(2, prefs().getInt(key, 1)));
    }

    /** A card on the first page: full width, or half for small ones; narrower than a tablet screen. */
    private LinearLayout.LayoutParams shaped(int height, boolean half) {
        int room = pager.getWidth() - dp(40);
        if (tablet()) room = Math.min(room, dp(520));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(half ? room / 2 : room, dp(height));
        lp.gravity = half ? Gravity.LEFT : Gravity.CENTER_HORIZONTAL;
        lp.setMargins(dp(8), 0, dp(8), dp(10));
        return lp;
    }

    // Holding a widget offers its sizes.
    private void resizable(View card, final String key, final String toggle) {
        card.setOnLongClickListener(v -> {
            dialog().setTitle("Widget size")
                    .setItems(new String[]{"Small", "Medium", "Large", "Remove"}, (d, which) -> {
                        if (which < 3) prefs().edit().putInt(key, which).apply();
                        else if (toggle != null) prefs().edit().putBoolean(toggle, false).apply();
                        else {
                            new java.io.File(getFilesDir(), "frame.jpg").delete();
                            prefs().edit().remove("frameStamp").apply();
                        }
                        render();
                    })
                    .show();
            return true;
        });
    }

    private String songTitle() {
        if (MusicService.live != null && MusicService.current >= 0
                && MusicService.current < MusicService.songs.size()) {
            return MusicService.songs.get(MusicService.current).title;
        }
        return "Music";
    }

    private View musicCard() {
        GlassLayout card = new GlassLayout(this, wallpaper, 22);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(6), dp(8), dp(6));
        final TextView title = text(songTitle(), 14);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setGravity(Gravity.LEFT);
        card.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        String[] signs = {"\u23EE", "\u23EF", "\u23ED"};
        String[] names = {"Previous", "Play or pause", "Next"};
        final int[] keys = {android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, android.view.KeyEvent.KEYCODE_MEDIA_NEXT};
        for (int i = 0; i < 3; i++) {
            final int which = i;
            TextView key = text(signs[i], 22);
            key.setContentDescription(names[i]);
            key.setPadding(dp(12), dp(8), dp(12), dp(8));
            // Media keys reach whichever music app is playing, including this one.
            key.setOnClickListener(v -> {
                android.media.AudioManager audio = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
                audio.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keys[which]));
                audio.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keys[which]));
                title.postDelayed(() -> title.setText(songTitle()), 600);
            });
            card.addView(key);
        }
        card.setOnClickListener(v -> safeStart(new Intent(this, MusicActivity.class)));
        return card;
    }

    // A folder opened out on the first page, so its apps are one tap away.
    private View bigFolderCard(final Item folder, List<Apps.App> in) {
        GlassLayout card = new GlassLayout(this, wallpaper, 26);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(6), dp(6), dp(6), dp(6));
        TextView title = text(folder.folder + "  \u203A", 14);
        title.setOnClickListener(v -> openFolder(folder));
        card.addView(title, new LinearLayout.LayoutParams(-1, dp(32)));
        LinearLayout row = null;
        for (int i = 0; i < Math.max(4, (in.size() + 3) / 4 * 4); i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(this);
                card.addView(row, new LinearLayout.LayoutParams(-1, dp(iconSize() + 12)));
            }
            View cell = i < in.size() ? appView(in.get(i), false) : new View(this);
            row.addView(cell, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return card;
    }

    private View photoCard(java.io.File file) {
        android.widget.ImageView photo = new android.widget.ImageView(this);
        photo.setImageBitmap(android.graphics.BitmapFactory.decodeFile(file.getPath()));
        photo.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        photo.setContentDescription("Your photo");
        android.graphics.drawable.GradientDrawable shape = card(0x22FFFFFF, 22);
        photo.setBackground(shape);
        photo.setClipToOutline(true);
        return photo;
    }

    private LinearLayout newPage(int width) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12), 0, dp(12), 0);
        pager.strip.addView(page, new LinearLayout.LayoutParams(width, -1));
        return page;
    }

    private void render() {
        pill.setText(editing ? "Done" : "\uD83D\uDD0D " + tr("Search"));
        dock.removeAllViews();
        badges.clear();
        for (String k : docked) {
            if (byKey.containsKey(k)) {
                dock.addView(cell(new Item(k), false, true), new LinearLayout.LayoutParams(0, -2, 1));
            }
        }
        int width = pager.getWidth(), height = pager.getHeight();
        if (width == 0 || height == 0) return;
        int current = pager.page();
        if (clockCard.getParent() != null) ((ViewGroup) clockCard.getParent()).removeView(clockCard);
        pager.strip.removeAllViews();

        List<Item> visible = new ArrayList<>();
        for (Item item : items) {
            if (item.gap) visible.add(item);
            for (String k : item.keys) {
                if (byKey.containsKey(k)) {
                    visible.add(item);
                    break;
                }
            }
        }
        int tall = prefs().getInt("clock", 0) >= 2 ? 180 : prefs().getInt("clock", 0) == 0 ? 150 : 120;
        int columns = columns();
        int cellW = (width - dp(24)) / columns, cellH = dp(iconSize() + 36);
        final String note = prefs().getString("note", "");
        final boolean gauge = prefs().getBoolean("batteryWidget", false);
        int head = dp(tall + 20) + (note.isEmpty() ? 0 : dp(80)) + (gauge ? dp(BATTERY[size("batterySize")] + 10) : 0);
        final boolean player = prefs().getBoolean("musicWidget", false);
        final java.io.File frame = new java.io.File(getFilesDir(), "frame.jpg");
        head += (player ? dp(MUSIC[size("musicSize")] + 10) : 0)
                + (frame.exists() ? dp(PHOTO[size("photoSize")] + 10) : 0);
        Item chosen = null;
        for (Item item : items) {
            if (item.folder != null && item.folder.equals(prefs().getString("bigFolder", ""))) chosen = item;
        }
        final Item big = chosen;
        final List<Apps.App> bigApps = new ArrayList<>();
        if (big != null) for (String k : big.keys) if (byKey.containsKey(k) && bigApps.size() < 8) bigApps.add(byKey.get(k));
        final int bigHeight = dp(46) + (bigApps.size() > 4 ? 2 : 1) * dp(iconSize() + 12);
        if (!bigApps.isEmpty()) head += bigHeight + dp(10);
        int firstRows = Math.max(1, (height - head) / cellH);
        int otherRows = Math.max(1, height / cellH);

        // Widgets take their places first; icons then fill whatever is left.
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        List<boolean[][]> used = new ArrayList<>();
        List<Spot> spots = new ArrayList<>();
        for (int id : widgetIds()) {
            AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
            if (info == null) continue;
            Spot s = place(id, info, used, columns, firstRows, otherRows,
                    cellW, (height - head) / firstRows);
            if (s != null) spots.add(s);
        }

        int slot = 0, number = 0;
        int wanted = prefs().getInt("minPages", 1);
        do {
            boolean first = number == 0;
            LinearLayout page = newPage(width);
            page.setOnLongClickListener(v -> {
                customise();
                return true;
            });
            page.setOnClickListener(v -> {
                long now = android.os.SystemClock.uptimeMillis();
                if (now - lastTap < 350) doubleTap();
                lastTap = now;
            });
            if (first) {
                LinearLayout.LayoutParams lp = shaped(tall, false);
                lp.bottomMargin = dp(20);
                page.addView(clockCard, lp);
                if (!note.isEmpty()) {
                    GlassLayout card = new GlassLayout(this, wallpaper, 22);
                    card.setPadding(dp(16), dp(8), dp(16), dp(8));
                    card.setGravity(Gravity.CENTER_VERTICAL);
                    TextView words = text(note, 14);
                    words.setMaxLines(2);
                    words.setEllipsize(TextUtils.TruncateAt.END);
                    card.addView(words, new LinearLayout.LayoutParams(-1, -2));
                    card.setOnClickListener(v -> editNote());
                    LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-1, dp(70));
                    under.setMargins(dp(8), 0, dp(8), dp(10));
                    page.addView(card, under);
                }
                liquid = null;
                if (gauge) {
                    GlassLayout card = new GlassLayout(this, wallpaper, 22);
                    liquid = new BatteryView(this, quiet());
                    liquid.set(level, plugged);
                    card.addView(liquid, new LinearLayout.LayoutParams(-1, -1));
                    resizable(card, "batterySize", "batteryWidget");
                    page.addView(card, shaped(BATTERY[size("batterySize")], size("batterySize") == 0));
                }
                if (player) {
                    View music = musicCard();
                    resizable(music, "musicSize", "musicWidget");
                    page.addView(music, shaped(MUSIC[size("musicSize")], false));
                }
                if (frame.exists()) {
                    View photo = photoCard(frame);
                    resizable(photo, "photoSize", null);
                    page.addView(photo, shaped(PHOTO[size("photoSize")], size("photoSize") == 0));
                }
                if (!bigApps.isEmpty()) {
                    LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-1, bigHeight);
                    under.setMargins(dp(8), 0, dp(8), dp(10));
                    page.addView(bigFolderCard(big, bigApps), under);
                }
            }
            final int rows = first ? firstRows : otherRows;
            final int rowHeight = (first ? height - head : height) / rows;
            final FrameLayout grid = new FrameLayout(this);
            page.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
            final int at = number, before = slot;
            page.setOnDragListener((v, e) -> {
                if (e.getAction() == DragEvent.ACTION_DROP) {
                    if (e.getLocalState() instanceof Integer) {
                        dropWidget((Integer) e.getLocalState(), at,
                                (int) (e.getX() - grid.getLeft()), (int) (e.getY() - grid.getTop()),
                                cellW, rowHeight);
                    } else {
                        int c = Math.max(0, Math.min(columns - 1, (int) ((e.getX() - grid.getLeft()) / cellW)));
                        int r = Math.max(0, Math.min(rows - 1, (int) ((e.getY() - grid.getTop()) / rowHeight)));
                        dropInSpace((Item) e.getLocalState(), spots, at, columns, c, r, before, visible);
                    }
                }
                flipAtEdge(v, e);
                return dragEvent(e);
            });
            boolean[][] taken = sheetFor(used, number, firstRows, otherRows, columns);
            for (Spot s : spots) {
                if (s.page == number) addWidget(grid, s, cellW, rowHeight);
            }
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < columns; c++) {
                    if (taken[r][c]) continue;
                    int here = slot++;
                    if (here >= visible.size() || visible.get(here).gap) continue;
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(cellW, -2);
                    lp.leftMargin = c * cellW;
                    lp.topMargin = r * rowHeight;
                    grid.addView(cell(visible.get(here), true, false), lp);
                }
            }
            number++;
        } while ((slot < visible.size() || number < used.size() || number < wanted) && number < 40);
        buildLibrary(newPage(width));
        updateBadges();
        pager.post(() -> pager.goTo(current, false));
    }

    /** The last page: every visible app sorted into groups. */
    private void buildLibrary(LinearLayout page) {
        Map<String, List<Apps.App>> groups = new TreeMap<>();
        for (Apps.App a : apps) {
            if (!groups.containsKey(a.group)) groups.put(a.group, new ArrayList<Apps.App>());
            groups.get(a.group).add(a);
        }
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("App Library", 24);
        title.setPadding(0, dp(8), 0, dp(12));
        list.addView(title);
        for (Map.Entry<String, List<Apps.App>> group : groups.entrySet()) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(8), dp(10), dp(8), dp(10));
            box.setBackground(card(dark() ? 0x99101018 : 0x44FFFFFF, 26));
            box.addView(text(group.getKey(), 15));
            List<Apps.App> in = group.getValue();
            for (int i = 0; i < in.size(); i += 4) {
                LinearLayout row = new LinearLayout(this);
                for (int j = i; j < i + 4; j++) {
                    View v = j < in.size() ? appView(in.get(j), true) : new View(this);
                    row.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = dp(12);
                box.addView(row, lp);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(12);
            list.addView(box, lp);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
    }

    private void drawDots() {
        int count = pager.strip.getChildCount();
        // No swipe gestures on the library page, where swiping scrolls the list.
        pager.gestures = pager.page() < count - 1;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < count; i++) b.append(i == pager.page() ? "\u25CF  " : "\u25CB  ");
        dots.setText(b.toString().trim());
    }

    private int columns() {
        int choice = prefs().getInt("columns", 0);
        if (tablet()) {
            boolean sideways = getResources().getDisplayMetrics().widthPixels
                    > getResources().getDisplayMetrics().heightPixels;
            return (choice == 1 ? 7 : choice == 2 ? 5 : 6) + (sideways ? 2 : 0);
        }
        return choice == 1 ? 5 : choice == 2 ? 3 : 4;
    }

    private void doubleTap() {
        int choice = prefs().getInt("double", 0);
        if (editing || choice == 3) return;
        if (choice == 1) openDrawer();
        else if (choice == 2) controlCentre();
        else if (TouchService.live != null && Build.VERSION.SDK_INT >= 28) {
            TouchService.live.performGlobalAction(
                    android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
        } else toast("Turn on Assistive Touch to lock with a double tap");
    }

    private void rename(Apps.App app) {
        final EditText name = new EditText(this);
        name.setText(app.label);
        name.setSingleLine(true);
        dialog().setTitle("Rename").setView(name)
                .setPositiveButton("Save", (d, w) -> {
                    String s = name.getText().toString().trim();
                    if (s.isEmpty()) prefs().edit().remove("name_" + app.key()).apply();
                    else prefs().edit().putString("name_" + app.key(), s).apply();
                    loadApps();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private int iconSize() {
        int choice = prefs().getInt("size", 0);
        return (choice == 1 ? 50 : choice == 2 ? 68 : 60) + (tablet() ? 14 : 0);
    }

    /** A red count on an icon, for one app or a whole folder. */
    private static class Badge {
        TextView view;
        List<String> keys;
    }
    private final List<Badge> badges = new ArrayList<>();

    private void badge(LinearLayout box, List<String> keys) {
        View icon = box.getChildAt(0);
        box.removeViewAt(0);
        FrameLayout holder = new FrameLayout(this);
        holder.addView(icon, new FrameLayout.LayoutParams(dp(iconSize()), dp(iconSize()), Gravity.CENTER));
        Badge b = new Badge();
        b.view = text("", 11);
        b.view.setBackground(card(0xFFFF3B30, 10));
        b.view.setMinWidth(dp(20));
        b.view.setPadding(dp(5), 0, dp(5), dp(1));
        holder.addView(b.view, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT));
        b.keys = keys;
        // Fill it in straight away, so an icon with nothing waiting never shows a dot.
        fill(b, Extras.counts(this));
        box.addView(holder, 0, new LinearLayout.LayoutParams(dp(iconSize() + 8), dp(iconSize())));
        badges.add(b);
    }

    private void updateBadges() {
        Map<String, Integer> counts = Extras.counts(this);
        for (Badge b : badges) fill(b, counts);
        int total = 0;
        for (int n : counts.values()) total += n;
        // The first count after starting isn't news.
        if (waiting >= 0 && total > waiting && prefs().getBoolean("edgeGlow", false) && !quiet()) glow();
        waiting = total;
    }

    private int waiting = -1;

    /** A frame of light that flashes round the screen once. */
    private void glow() {
        final View frame = new View(this);
        android.graphics.drawable.GradientDrawable edge = new android.graphics.drawable.GradientDrawable();
        edge.setStroke(dp(5), accent());
        edge.setCornerRadius(dp(30));
        frame.setBackground(edge);
        frame.setAlpha(0);
        root.addView(frame, new FrameLayout.LayoutParams(-1, -1));
        frame.animate().alpha(1).setDuration(350).withEndAction(() ->
                frame.animate().alpha(0).setDuration(900).withEndAction(() -> root.removeView(frame)));
    }

    private void fill(Badge b, Map<String, Integer> counts) {
        int n = 0;
        for (String k : b.keys) {
            Apps.App a = byKey.get(k);
            Integer c = a == null || a.pkg.equals(getPackageName()) ? null : counts.get(a.pkg);
            if (c != null) n += c;
        }
        b.view.setText(n > 99 ? "99+" : String.valueOf(n));
        b.view.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
    }

    private LinearLayout box(android.graphics.drawable.Drawable picture, String name, boolean withLabel) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(picture);
        box.addView(icon, new LinearLayout.LayoutParams(dp(iconSize()), dp(iconSize())));
        if (withLabel && prefs().getBoolean("names", true)) {
            TextView t = text(name, 12);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        box.setContentDescription(name);
        return box;
    }

    /** A plain tappable app, used in the library, search and folders. */
    private View appView(Apps.App app, boolean withLabel) {
        LinearLayout v = box(app.icon, app.label, withLabel);
        badge(v, Collections.singletonList(app.key()));
        if (Extras.blocked(this, app)) v.setAlpha(.35f);
        pressable(v);
        v.setOnClickListener(x -> {
            Apps.source = x;
            Apps.open(this, app);
        });
        v.setOnLongClickListener(x -> {
            appMenu(app);
            return true;
        });
        return v;
    }

    private android.graphics.drawable.Drawable folderIcon(Item item) {
        int size = dp(64), small = size * 3 / 10, gap = size / 10;
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x88FFFFFF);
        c.drawRoundRect(new RectF(0, 0, size, size), size * .23f, size * .23f, p);
        int n = 0;
        for (String k : item.keys) {
            Apps.App a = byKey.get(k);
            if (a == null || n == 4) continue;
            int x = gap * 3 / 2 + (n % 2) * (small + gap), y = gap * 3 / 2 + (n / 2) * (small + gap);
            android.graphics.drawable.Drawable d = a.icon.getConstantState().newDrawable();
            d.setBounds(x, y, x + small, y + small);
            d.draw(c);
            n++;
        }
        return new android.graphics.drawable.BitmapDrawable(getResources(), b);
    }

    /** A home or dock slot that can be dragged. */
    private View cell(final Item item, boolean withLabel, final boolean inDock) {
        final Apps.App app = item.folder == null ? byKey.get(item.keys.get(0)) : null;
        final LinearLayout v = app != null ? box(app.icon, app.label, withLabel)
                : box(folderIcon(item), item.folder, withLabel);
        badge(v, item.keys);
        if (app != null && Extras.blocked(this, app)) v.setAlpha(.35f);
        if (editing) {
            RotateAnimation wiggle = new RotateAnimation(-2.5f, 2.5f,
                    Animation.RELATIVE_TO_SELF, .5f, Animation.RELATIVE_TO_SELF, .5f);
            wiggle.setDuration(130);
            wiggle.setRepeatMode(Animation.REVERSE);
            wiggle.setRepeatCount(Animation.INFINITE);
            v.startAnimation(wiggle);
        }
        v.setOnClickListener(x -> {
            if (app == null) {
                tapped = x;
                openFolder(item);
            }
            else if (editing) appMenu(app);
            else {
                Apps.source = x;
                Apps.open(this, app);
            }
        });
        if (!editing) {
            final float[] from = new float[2];
            v.setOnTouchListener((x, e) -> {
                int action = e.getAction();
                if (action == MotionEvent.ACTION_DOWN) {
                    from[0] = e.getRawX();
                    from[1] = e.getRawY();
                    x.animate().scaleX(.9f).scaleY(.9f).setDuration(90).start();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    x.animate().scaleX(1).scaleY(1).setDuration(90).start();
                    float up = from[1] - e.getRawY();
                    Apps.App other = app == null ? null
                            : byKey.get(prefs().getString("swipe_" + app.key(), ""));
                    if (action == MotionEvent.ACTION_UP && other != null && up > dp(35)
                            && up > Math.abs(e.getRawX() - from[0])) {
                        pager.iconSwiped = true;
                        x.cancelLongPress();
                        x.setPressed(false);
                        Apps.open(this, other);
                        return true;
                    }
                }
                return false;
            });
        }
        v.setOnLongClickListener(x -> {
            editing = true;
            dragging = true;
            pill.setText("Done");
            if (!quiet() && fx("fxRipple")) LiquidFx.ripple(root, x);
            ClipData data = ClipData.newPlainText("app", "");
            x.startDrag(data, new View.DragShadowBuilder(x), item, 0);
            return true;
        });
        v.setOnDragListener((x, e) -> {
            if (e.getLocalState() instanceof Integer) return false;
            if (e.getAction() == DragEvent.ACTION_DROP) {
                if (inDock) dropOnDock((Item) e.getLocalState());
                else dropOn((Item) e.getLocalState(), item, e.getX() / Math.max(1, x.getWidth()));
            }
            if (!quiet() && fx("fxEdge") && x != null) {
                if (e.getAction() == DragEvent.ACTION_DRAG_ENTERED) LiquidFx.press(x, true);
                else if (e.getAction() == DragEvent.ACTION_DRAG_EXITED
                        || e.getAction() == DragEvent.ACTION_DROP) LiquidFx.press(x, false);
            }
            flipAtEdge(x, e);
            return dragEvent(e);
        });
        return v;
    }

    // ---- Moving icons ----

    private boolean dragEvent(DragEvent e) {
        if (e.getAction() == DragEvent.ACTION_DRAG_ENDED && dragging) {
            dragging = false;
            pager.post(() -> {
                saveLayout();
                render();
            });
        }
        return true;
    }

    private void flipAtEdge(View v, DragEvent e) {
        if (e.getAction() != DragEvent.ACTION_DRAG_LOCATION) return;
        int[] at = new int[2];
        v.getLocationOnScreen(at);
        float x = at[0] + e.getX(), width = pager.getWidth();
        long now = System.currentTimeMillis();
        if (now - lastFlip < 700) return;
        if (x < width * .08f) pager.goTo(pager.page() - 1, true);
        else if (x > width * .92f) pager.goTo(Math.min(pager.page() + 1, pager.strip.getChildCount() - 2), true);
        else return;
        lastFlip = now;
    }

    // Takes the dragged thing out of wherever it was and returns the slot to re-insert.
    private Item lift(Item dragged) {
        if (items.contains(dragged)) {
            items.remove(dragged);
            return dragged;
        }
        docked.remove(dragged.keys.get(0));
        return dragged;
    }

    private void dropOn(Item dragged, Item target, float x) {
        if (dragged == target || !items.contains(target)) return;
        if (x > .25f && x < .75f && dragged.folder == null) {
            lift(dragged);
            if (target.folder == null) target.folder = "Folder";
            target.keys.add(dragged.keys.get(0));
            return;
        }
        lift(dragged);
        items.add(items.indexOf(target) + (x < .5f ? 0 : 1), dragged);
    }

    private void dropAtEnd(Item dragged) {
        // Only dock icons need a new place when dropped on empty space.
        if (!items.contains(dragged)) items.add(lift(dragged));
    }

    private static Item gap() {
        Item item = new Item();
        item.gap = true;
        return item;
    }

    // Dropped on empty space: the icon stays exactly there and the space it left stays empty.
    private void dropInSpace(Item dragged, List<Spot> spots, int page, int columns, int col, int row,
                             int before, List<Item> visible) {
        // Count the free cells above and to the left, skipping those under widgets.
        int target = before;
        for (int r = 0; r <= row; r++) {
            for (int c = 0; c < (r == row ? col + 1 : columns); c++) {
                boolean covered = false;
                for (Spot s : spots) {
                    if (s.page == page && c >= s.col && c < s.col + s.wide
                            && r >= s.row && r < s.row + s.high) covered = true;
                }
                if (r == row && c == col) {
                    if (covered) return;
                } else if (!covered) target++;
            }
        }
        if (target < visible.size() && visible.get(target) == dragged) return;
        int old = items.indexOf(dragged);
        if (old >= 0) items.set(old, gap());
        else docked.remove(dragged.keys.get(0));
        if (target >= visible.size()) {
            for (int i = visible.size(); i < target; i++) items.add(gap());
            items.add(dragged);
        } else {
            Item there = visible.get(target);
            if (there.gap) items.set(items.indexOf(there), dragged);
            else items.add(items.indexOf(there), dragged);
        }
        while (!items.isEmpty() && items.get(items.size() - 1).gap) items.remove(items.size() - 1);
    }

    private void dropOnDock(Item dragged) {
        if (dragged.folder != null || docked.contains(dragged.keys.get(0))) return;
        if (docked.size() >= 4) {
            toast("Dock is full");
            return;
        }
        docked.add(dragged.keys.get(0));
        items.remove(dragged);
    }

    // ---- Menus ----

    private void openFolder(final Item folder) {
        final List<Apps.App> in = new ArrayList<>();
        for (String k : folder.keys) if (byKey.containsKey(k)) in.add(byKey.get(k));
        if (editing) {
            final EditText name = new EditText(this);
            name.setText(folder.folder);
            String[] names = new String[in.size()];
            for (int i = 0; i < names.length; i++) names[i] = "Remove " + in.get(i).label;
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            list.addView(name);
            for (int i = 0; i < names.length; i++) {
                final String key = in.get(i).key();
                Button b = new Button(this);
                b.setText(names[i]);
                b.setOnClickListener(v -> {
                    if (!folder.keys.remove(key)) return;
                    items.add(items.indexOf(folder) + 1, new Item(key));
                    v.setVisibility(View.GONE);
                });
                list.addView(b);
            }
            ScrollView scroll = new ScrollView(this);
            scroll.addView(list);
            dialog().setTitle("Edit folder").setView(scroll)
                    .setPositiveButton("Save", null)
                    .setOnDismissListener(d -> {
                        String s = name.getText().toString().replace('\t', ' ').replace('\n', ' ').trim();
                        // The big folder follows its new name.
                        if (!s.isEmpty() && folder.folder.equals(prefs().getString("bigFolder", ""))) {
                            prefs().edit().putString("bigFolder", s).apply();
                        }
                        if (!s.isEmpty()) folder.folder = s;
                        if (folder.keys.isEmpty()) items.remove(folder);
                        saveLayout();
                        render();
                    })
                    .show();
            return;
        }
        GridView grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setVerticalSpacing(dp(18));
        grid.setPadding(dp(8), dp(16), dp(8), dp(16));
        grid.setAdapter(new BaseAdapter() {
            public int getCount() { return in.size(); }
            public Object getItem(int i) { return in.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup p) { return appView(in.get(i), true); }
        });
        GlassLayout panel = sheet(folder.folder);
        int rows = (in.size() + 2) / 3;
        int tall = Math.min(dp(rows * (iconSize() + 52) + 30),
                getResources().getDisplayMetrics().heightPixels / 2);
        panel.addView(grid, new LinearLayout.LayoutParams(-1, tall));
        final boolean opened = folder.folder.equals(prefs().getString("bigFolder", ""));
        TextView toggle = glassTile(opened ? "Remove big folder" : "Show as big folder", 14);
        toggle.setOnClickListener(v -> {
            if (opened) prefs().edit().remove("bigFolder").apply();
            else prefs().edit().putString("bigFolder", folder.folder).apply();
            closeControls();
            render();
            if (!opened) toast("Added to the first home page");
        });
        panel.addView(toggle, new LinearLayout.LayoutParams(-1, dp(44)));
        overlay(panel, -2);
        if (!quiet() && fx("fxFolder") && tapped != null && tapped.isAttachedToWindow()) {
            LiquidFx.droplet(panel, tapped);
        }
    }

    // Swiping up on one icon can open another app.
    private void swipeAction(Apps.App app) {
        String[] names = new String[apps.size() + 1];
        names[0] = "Nothing";
        for (int i = 0; i < apps.size(); i++) names[i + 1] = apps.get(i).label;
        dialog().setTitle("Swipe up on " + app.label + " opens").setItems(names, (d, which) -> {
            if (which == 0) prefs().edit().remove("swipe_" + app.key()).apply();
            else prefs().edit().putString("swipe_" + app.key(), apps.get(which - 1).key()).apply();
        }).show();
    }

    private void editNote() {
        final EditText box = new EditText(this);
        box.setText(prefs().getString("note", ""));
        box.setHint("Write something to remember");
        box.setMaxLines(5);
        dialog().setTitle("Quick note").setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    prefs().edit().putString("note", box.getText().toString().trim()).apply();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void appMenu(final Apps.App app) {
        final boolean inDock = docked.contains(app.key());
        final boolean locked = set("locked").contains(app.key());
        String[] choices = {inDock ? "Remove from dock" : "Add to dock",
                locked ? "Unlock app" : "Lock app", "Hide app", "App info", "Uninstall", "Move icons",
                "Rename", "Swipe-up action"};
        dialog().setTitle(app.label).setItems(choices, (d, which) -> {
            Uri uri = Uri.parse("package:" + app.pkg);
            if (which == 0) {
                if (inDock) {
                    docked.remove(app.key());
                    items.add(new Item(app.key()));
                } else if (docked.size() < 4) {
                    for (Item item : items) item.keys.remove(app.key());
                    docked.add(app.key());
                } else toast("Dock is full");
                saveLayout();
                render();
            } else if (which == 1) {
                Runnable change = () -> {
                    Set<String> s = set("locked");
                    if (!s.remove(app.key())) s.add(app.key());
                    save("locked", s);
                };
                if (locked) auth(change);
                else change.run();
            } else if (which == 2) {
                auth(() -> {
                    Set<String> s = set("hidden");
                    s.add(app.key());
                    save("hidden", s);
                    loadApps();
                });
            } else if (which == 3) {
                safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri));
            } else if (which == 4) {
                safeStart(new Intent(Intent.ACTION_DELETE, uri));
            } else if (which == 6) {
                rename(app);
            } else if (which == 7) {
                swipeAction(app);
            } else {
                editing = true;
                render();
            }
        }).show();
    }

    // ---- Widgets from other apps ----

    @Override
    protected void onStart() {
        super.onStart();
        try { host.startListening(); } catch (Exception ignored) {}
    }

    @Override
    protected void onStop() {
        closeControls();
        try { host.stopListening(); } catch (Exception ignored) {}
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("widget", pendingWidget);
    }

    private List<Integer> widgetIds() {
        List<Integer> ids = new ArrayList<>();
        for (String s : prefs().getString("widgets", "").split(",")) {
            if (!s.isEmpty()) ids.add(Integer.parseInt(s));
        }
        return ids;
    }

    private void saveWidgets(List<Integer> ids) {
        prefs().edit().putString("widgets", TextUtils.join(",", ids)).apply();
    }

    /** Where one widget sits: page, top-left cell, and size in cells. */
    private static class Spot {
        int id, page, col, row, wide, high;
        AppWidgetProviderInfo info;
    }

    // Page, column, row, width, height. A width or height of 0 means the widget's own size.
    private int[] savedSpot(int id) {
        int[] v = {0, -1, -1, 0, 0};
        String[] f = prefs().getString("wpos_" + id, "").split(",");
        if (f.length == 5) for (int i = 0; i < 5; i++) v[i] = Integer.parseInt(f[i]);
        return v;
    }

    private void saveSpot(int id, int page, int col, int row, int wide, int high) {
        prefs().edit().putString("wpos_" + id, page + "," + col + "," + row + "," + wide + "," + high)
                .apply();
    }

    private boolean[][] sheetFor(List<boolean[][]> used, int page, int firstRows, int otherRows, int columns) {
        while (used.size() <= page) used.add(new boolean[used.isEmpty() ? firstRows : otherRows][columns]);
        return used.get(page);
    }

    private static boolean free(boolean[][] taken, int col, int row, int wide, int high) {
        if (col < 0 || row < 0 || row + high > taken.length || col + wide > taken[0].length) return false;
        for (int r = row; r < row + high; r++) {
            for (int c = col; c < col + wide; c++) if (taken[r][c]) return false;
        }
        return true;
    }

    // The size the widget's own app asks for, rounded up to whole cells.
    private int[] cells(AppWidgetProviderInfo info, int cellW, int cellH) {
        if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0 && info.targetCellHeight > 0) {
            return new int[]{info.targetCellWidth, info.targetCellHeight};
        }
        return new int[]{Math.max(1, (info.minWidth + cellW - 1) / cellW),
                Math.max(1, (info.minHeight + cellH - 1) / cellH)};
    }

    private Spot place(int id, AppWidgetProviderInfo info, List<boolean[][]> used, int columns,
                       int firstRows, int otherRows, int cellW, int cellH) {
        int[] saved = savedSpot(id), natural = cells(info, cellW, cellH);
        for (int page = Math.max(0, saved[0]); page < 30; page++) {
            boolean[][] taken = sheetFor(used, page, firstRows, otherRows, columns);
            int wide = Math.min(columns, saved[3] > 0 ? saved[3] : natural[0]);
            int high = Math.min(taken.length, saved[4] > 0 ? saved[4] : natural[1]);
            int col = saved[1], row = saved[2];
            // A spot dragged past the bottom or side settles at the edge.
            if (col >= 0) col = Math.min(col, columns - wide);
            if (row >= 0) row = Math.min(row, taken.length - high);
            boolean found = page == saved[0] && free(taken, col, row, wide, high);
            for (int r = 0; !found && r <= taken.length - high; r++) {
                for (int c = 0; !found && c <= columns - wide; c++) {
                    if (free(taken, c, r, wide, high)) {
                        col = c;
                        row = r;
                        found = true;
                    }
                }
            }
            if (!found) continue;
            for (int r = row; r < row + high; r++) {
                for (int c = col; c < col + wide; c++) taken[r][c] = true;
            }
            Spot s = new Spot();
            s.id = id;
            s.info = info;
            s.page = page;
            s.col = col;
            s.row = row;
            s.wide = wide;
            s.high = high;
            return s;
        }
        return null;
    }

    private void addWidget(FrameLayout grid, final Spot s, int cellW, int cellH) {
        try {
            android.appwidget.AppWidgetHostView view = host.createView(this, s.id, s.info);
            int width = s.wide * cellW, height = s.high * cellH;
            float density = getResources().getDisplayMetrics().density;
            int w = Math.round(width / density), h = Math.round(height / density);
            view.updateAppWidgetSize(null, w, h, w, h);
            final HoldFrame frame = new HoldFrame(this, () -> {
                dragging = true;
                View shadow = grid.findViewWithTag(s.id);
                dragSpot = s;
                shadow.startDrag(ClipData.newPlainText("widget", ""),
                        new View.DragShadowBuilder(shadow), Integer.valueOf(s.id), 0);
            });
            frame.setTag(s.id);
            frame.addView(view, new FrameLayout.LayoutParams(-1, -1));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width, height);
            lp.leftMargin = s.col * cellW;
            lp.topMargin = s.row * cellH;
            grid.addView(frame, lp);
        } catch (Exception e) {
            toast("A widget couldn't load");
        }
    }

    // The widget that was moved gets first choice of space; the icons shuffle round it.
    private void moveToFront(int id) {
        List<Integer> ids = widgetIds();
        ids.remove(Integer.valueOf(id));
        ids.add(0, id);
        saveWidgets(ids);
    }

    private void dropWidget(int id, int page, int x, int y, int cellW, int cellH) {
        final Spot s = dragSpot;
        if (s == null || s.id != id) return;
        // The finger holds the middle of the widget.
        int col = Math.round((x - s.wide * cellW / 2f) / cellW);
        int row = Math.round((y - s.high * cellH / 2f) / cellH);
        col = Math.max(0, Math.min(columns() - s.wide, col));
        row = Math.max(0, row);
        moveToFront(id);
        saveSpot(id, page, col, row, savedSpot(id)[3], savedSpot(id)[4]);
        // Letting go without moving it opens its options instead.
        if (page == s.page && col == s.col && row == s.row) pager.post(() -> widgetMenu(s));
    }

    private void widgetMenu(final Spot s) {
        String[] choices = {"Wider", "Narrower", "Taller", "Shorter",
                "Move to next page", "Move to previous page", "Remove"};
        dialog().setTitle(s.info.loadLabel(getPackageManager())).setItems(choices, (d, which) -> {
            if (which == 6) removeWidget(s.id);
            else {
                int wide = s.wide + (which == 0 ? 1 : which == 1 ? -1 : 0);
                int high = s.high + (which == 2 ? 1 : which == 3 ? -1 : 0);
                int page = Math.max(0, s.page + (which == 4 ? 1 : which == 5 ? -1 : 0));
                moveToFront(s.id);
                saveSpot(s.id, page, s.col, s.row,
                        Math.max(1, Math.min(columns(), wide)), Math.max(1, high));
            }
            refresh();
        }).show();
    }

    private void removeWidget(int id) {
        host.deleteAppWidgetId(id);
        List<Integer> ids = widgetIds();
        ids.remove(Integer.valueOf(id));
        saveWidgets(ids);
        prefs().edit().remove("wpos_" + id).apply();
    }

    // A glass sheet that rises from the bottom; tapping outside closes it.
    private GlassLayout sheet(String title) {
        GlassLayout panel = new GlassLayout(this, wallpaper, 34);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(14), dp(14), dp(14));
        panel.setClickable(true);
        TextView t = text(title, 20);
        t.setPadding(0, 0, 0, dp(8));
        panel.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return panel;
    }

    private void overlay(GlassLayout panel, int height) {
        closeControls();
        controls = new FrameLayout(this);
        controls.setBackgroundColor(0x66000000);
        controls.setOnClickListener(v -> closeControls());
        FrameLayout.LayoutParams low = new FrameLayout.LayoutParams(-1, height, Gravity.BOTTOM);
        low.setMargins(dp(10), 0, dp(10), dp(56));
        controls.addView(panel, low);
        root.addView(controls);
        if (quiet()) return;
        panel.setTranslationY(dp(300));
        panel.animate().translationY(0).setDuration(320)
                .setInterpolator(new OvershootInterpolator(.8f)).start();
    }

    private TextView glassTile(String words, int size) {
        TextView t = text(words, size);
        android.graphics.drawable.GradientDrawable glass = card(0x33FFFFFF, 20);
        glass.setStroke(dp(1), 0x66FFFFFF);
        t.setBackground(glass);
        return t;
    }

    private int tallSheet() {
        return (int) (getResources().getDisplayMetrics().heightPixels * .74f);
    }

    private String appName(String pkg) {
        try {
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    // The widget drawn the way its own app says it looks.
    private View preview(AppWidgetProviderInfo info) {
        int density = getResources().getDisplayMetrics().densityDpi;
        if (Build.VERSION.SDK_INT >= 31 && info.previewLayout != 0) {
            try {
                RemoteViews views = new RemoteViews(info.provider.getPackageName(), info.previewLayout);
                return views.apply(getApplicationContext(), new FrameLayout(this));
            } catch (Exception ignored) {
                // Fall back to the preview picture below.
            }
        }
        ImageView picture = new ImageView(this);
        try {
            android.graphics.drawable.Drawable d = info.loadPreviewImage(this, density);
            if (d == null) d = info.loadIcon(this, density);
            picture.setImageDrawable(d);
        } catch (Exception ignored) {
            picture.setImageResource(R.drawable.icon);
        }
        return picture;
    }

    private View widgetCard(AppWidgetProviderInfo info, String line) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(10), dp(10), dp(10));
        android.graphics.drawable.GradientDrawable glass = card(0x26FFFFFF, 22);
        glass.setStroke(dp(1), 0x55FFFFFF);
        box.setBackground(glass);
        // The preview is only a picture, so touches go to the card.
        FrameLayout holder = new FrameLayout(this) {
            @Override public boolean onInterceptTouchEvent(MotionEvent e) { return true; }
            @Override public boolean onTouchEvent(MotionEvent e) { return false; }
        };
        holder.addView(preview(info), new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        box.addView(holder, new LinearLayout.LayoutParams(-1, dp(130)));
        box.addView(text(info.loadLabel(getPackageManager()), 14));
        box.addView(text(line, 12));
        return box;
    }

    private String size(AppWidgetProviderInfo info) {
        float density = getResources().getDisplayMetrics().density;
        int across = Math.max(1, Math.round((info.minWidth / density + 30) / 70));
        int down = Math.max(1, Math.round((info.minHeight / density + 30) / 70));
        return across + " \u00D7 " + down;
    }

    private LinearLayout column(GlassLayout panel) {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return list;
    }

    private void manageWidgets() {
        final List<Integer> ids = widgetIds();
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        GlassLayout panel = sheet("Widgets");
        TextView add = glassTile("+ Add a widget", 16);
        add.setOnClickListener(v -> pickWidget());
        panel.addView(add, new LinearLayout.LayoutParams(-1, dp(50)));
        LinearLayout list = column(panel);
        for (final Integer id : ids) {
            AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
            if (info == null) continue;
            View card = widgetCard(info, appName(info.provider.getPackageName()) + "  \u2022  Tap to remove");
            card.setOnClickListener(v -> {
                removeWidget(id);
                refresh();
                manageWidgets();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(10);
            list.addView(card, lp);
        }
        overlay(panel, tallSheet());
    }

    // Widgets grouped under the app they belong to.
    private void pickWidget() {
        final AppWidgetManager manager = AppWidgetManager.getInstance(this);
        final Map<String, List<AppWidgetProviderInfo>> byApp = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        final Map<String, String> packages = new HashMap<>();
        for (AppWidgetProviderInfo info : manager.getInstalledProviders()) {
            String name = appName(info.provider.getPackageName());
            if (!byApp.containsKey(name)) byApp.put(name, new ArrayList<AppWidgetProviderInfo>());
            byApp.get(name).add(info);
            packages.put(name, info.provider.getPackageName());
        }
        final List<Object> entries = new ArrayList<>();
        for (Map.Entry<String, List<AppWidgetProviderInfo>> app : byApp.entrySet()) {
            entries.add(app.getKey());
            entries.addAll(app.getValue());
        }
        GlassLayout panel = sheet("Choose a widget");
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(dp(10));
        list.setAdapter(new BaseAdapter() {
            public int getCount() { return entries.size(); }
            public Object getItem(int i) { return entries.get(i); }
            public long getItemId(int i) { return i; }
            @Override public int getViewTypeCount() { return 2; }
            @Override public int getItemViewType(int i) { return entries.get(i) instanceof String ? 0 : 1; }
            public View getView(int i, View old, ViewGroup parent) {
                if (entries.get(i) instanceof String) {
                    String name = (String) entries.get(i);
                    TextView t = text(name, 17);
                    t.setGravity(Gravity.CENTER_VERTICAL);
                    t.setPadding(dp(6), dp(8), 0, 0);
                    try {
                        android.graphics.drawable.Drawable icon =
                                getPackageManager().getApplicationIcon(packages.get(name));
                        icon.setBounds(0, 0, dp(32), dp(32));
                        t.setCompoundDrawables(icon, null, null, null);
                        t.setCompoundDrawablePadding(dp(10));
                    } catch (Exception ignored) {}
                    return t;
                }
                final AppWidgetProviderInfo info = (AppWidgetProviderInfo) entries.get(i);
                View card = widgetCard(info, size(info));
                card.setOnClickListener(v -> addWidget(info));
                return card;
            }
        });
        panel.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        overlay(panel, tallSheet());
    }

    private void addWidget(AppWidgetProviderInfo info) {
        closeControls();
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        pendingWidget = host.allocateAppWidgetId();
        if (manager.bindAppWidgetIdIfAllowed(pendingWidget, info.provider)) configureWidget();
        else {
            startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidget)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider), 20);
        }
    }

    private void configureWidget() {
        AppWidgetProviderInfo info = AppWidgetManager.getInstance(this).getAppWidgetInfo(pendingWidget);
        if (info != null && info.configure != null) {
            try {
                host.startAppWidgetConfigureActivityForResult(this, pendingWidget, 0, 21, null);
                return;
            } catch (Exception ignored) {
                // Some apps don't let their setup screen be opened; add the widget anyway.
            }
        }
        keepWidget();
    }

    private void keepWidget() {
        List<Integer> ids = widgetIds();
        ids.add(pendingWidget);
        saveWidgets(ids);
        // Start it on the page being looked at, if there is room there.
        saveSpot(pendingWidget, Math.max(0, Math.min(pager.page(), pager.strip.getChildCount() - 2)),
                -1, -1, 0, 0);
        pendingWidget = -1;
        refresh();
        toast("Widget added. Hold it to move or resize it.");
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if ((request != 20 && request != 21) || pendingWidget == -1) return;
        if (result != RESULT_OK) {
            host.deleteAppWidgetId(pendingWidget);
            pendingWidget = -1;
        } else if (request == 20) configureWidget();
        else keepWidget();
    }

    // ---- Control centre ----

    private void controlCentre() {
        overlay(ControlPanel.build(this, wallpaper, this::closeControls), -2);
    }

    private void closeControls() {
        if (controls == null) return;
        root.removeView(controls);
        controls = null;
    }

    // ---- Customise panel ----

    private String look() {
        return "" + dark() + accent() + prefs().getInt("dockStyle", 0) + prefs().getInt("font", 0) + prefs().getInt("tablet", 0) + size("batterySize") + size("musicSize") + size("photoSize") + prefs().getInt("glassStyle", 0)
                + prefs().getInt("clock", 0) + VideoBackground.file(this).lastModified() + saver() + Extras.focusing(this) + prefs().getInt("lang", 0)
                + fx("fxLight") + fx("fxBreathe");
    }

    // ---- Motion ----

    /** Pages shrink, turn or fade as they are swiped, depending on the chosen motion. */
    private void movePages() {
        int width = pager.getWidth(), motionStyle = quiet() ? 3 : prefs().getInt("pages", 0);
        if (width == 0) return;
        for (int i = 0; i < pager.strip.getChildCount(); i++) {
            View page = pager.strip.getChildAt(i);
            float off = Math.max(-1, Math.min(1, i - pager.getScrollX() / (float) width));
            float far = Math.abs(off);
            float scale = motionStyle == 0 ? 1 - far * .18f : 1;
            page.setScaleX(scale);
            page.setScaleY(scale);
            page.setRotationY(motionStyle == 1 ? off * 40 : 0);
            page.setAlpha(motionStyle == 3 ? 1 : 1 - far * (motionStyle == 2 ? 1 : .5f));
        }
    }

    /** Everything the home screen is built from: apps, saved choices and today's date. */
    private String signature() {
        Map<String, Object> saved = new TreeMap<String, Object>(prefs().getAll());
        saved.remove("checked");
        saved.remove("told");
        saved.remove("greeted");
        saved.remove("seenVersion");
        saved.remove("dailyDay");
        saved.remove("wallStamp");
        saved.remove("weather");
        saved.remove("weatherAt");
        StringBuilder apps = new StringBuilder();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(q, 0)) {
            // The install path changes whenever an app is updated.
            apps.append(r.activityInfo.name).append(r.activityInfo.applicationInfo.sourceDir);
        }
        return look() + saved + apps.toString().hashCode()
                + Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
    }

    private void refresh() {
        build();
        look = look();
        loadApps();
        setMotion(prefs().getBoolean("motion", true));
    }

    private void customise() {
        if (editing) return;
        GlassLayout box = sheet("Customise");

        LinearLayout colours = null;
        box.addView(new View(this), new LinearLayout.LayoutParams(-1, dp(10)));
        for (int i = 0; i < ACCENTS.length; i++) {
            if (i % 7 == 0) {
                colours = new LinearLayout(this);
                box.addView(colours);
            }
            final int index = i;
            View dot = new View(this);
            android.graphics.drawable.GradientDrawable circle = card(ACCENTS[i], 20);
            if (prefs().getInt("accent", 0) == i) circle.setStroke(dp(3), ink());
            dot.setBackground(circle);
            dot.setContentDescription(ACCENT_NAMES[i]);
            dot.setOnClickListener(v -> {
                prefs().edit().putBoolean("autoAccent", false).putInt("accent", index).apply();
                closeControls();
                refresh();
            });
            FrameLayout slot = new FrameLayout(this);
            slot.addView(dot, new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER));
            colours.addView(slot, new LinearLayout.LayoutParams(0, dp(40), 1));
        }

        boolean glass = prefs().getBoolean("glass", true), tint = prefs().getBoolean("tint", false);
        String[] names = {"Wallpaper", "Edit icons", glass ? "Glass: On" : "Glass: Off",
                tint ? "Tint: On" : "Tint: Off", dark() ? "Light mode" : "Dark mode", "All settings",
                "Widgets", "Control centre", "Assistive Touch", "Control settings",
                "Add home page", "Remove empty pages",
                "Quick note", "Focus mode", "Private space"};
        LinearLayout row = null;
        for (int i = 0; i < names.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                box.addView(row);
            }
            final int which = i;
            TextView t = glassTile(names[i], 13);
            t.setOnClickListener(v -> {
                closeControls();
                if (which == 14) {
                    safeStart(new Intent(this, PrivateActivity.class));
                } else if (which == 12) {
                    editNote();
                } else if (which == 13) {
                    Extras.focusMenu(this, this::refresh);
                } else if (which == 10) {
                    // Every page but the App Library is a home page.
                    int home = pager.strip.getChildCount() - 1;
                    prefs().edit().putInt("minPages", home + 1).apply();
                    render();
                    pager.post(() -> pager.post(() -> pager.goTo(home, true)));
                    toast("Page added. Hold an app and drag it here.");
                } else if (which == 11) {
                    prefs().edit().remove("minPages").apply();
                    render();
                } else if (which >= 8) {
                    openSettings(which == 8 ? "touch" : "control");
                } else if (which == 0) {
                    safeStart(new Intent(this, SettingsActivity.class).putExtra("pick", true));
                } else if (which == 1) {
                    editing = true;
                    render();
                } else if (which == 5) {
                    safeStart(new Intent(this, SettingsActivity.class));
                } else if (which == 6) {
                    manageWidgets();
                } else if (which == 7) {
                    controlCentre();
                } else {
                    if (which == 4) {
                        prefs().edit().putInt("theme", dark() ? 2 : 3).apply();
                        refresh();
                        return;
                    }
                    String key = which == 2 ? "glass" : which == 3 ? "tint" : "dark";
                    boolean value = which == 2 ? !glass : which == 3 ? !tint : !dark();
                    prefs().edit().putBoolean(key, value).apply();
                    refresh();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(54), 1);
            lp.setMargins(dp(4), dp(8), dp(4), 0);
            row.addView(t, lp);
        }
        overlay(box, -2);
    }

    private void openSettings(String part) {
        safeStart(new Intent(this, SettingsActivity.class).putExtra("to", part));
    }

    // Icons dip slightly while pressed.
    private void pressable(View v) {
        v.setOnTouchListener((x, e) -> {
            boolean down = e.getAction() == MotionEvent.ACTION_DOWN;
            if (down || e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                x.animate().scaleX(down ? .9f : 1).scaleY(down ? .9f : 1).setDuration(90).start();
            }
            return false;
        });
    }

    // ---- Search ----

    private void buildDrawer(FrameLayout parent) {
        drawer = new GlassLayout(this, wallpaper, 36);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setPadding(dp(12), dp(12), dp(12), dp(4));
        drawer.setClickable(true);
        drawer.setVisibility(View.GONE);
        search = new EditText(this);
        search.setHint(prefs().getInt("lang", 0) == 1 ? tr("Search") : tr("Search apps or the web"));
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v, action, event) -> {
            String q = search.getText().toString().trim();
            if (q.isEmpty()) return false;
            if (shown.size() == 1) Apps.open(this, shown.get(0));
            else safeStart(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))));
            closeDrawer();
            return true;
        });
        search.setSingleLine(true);
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(0xCCFFFFFF);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (c > b && prefs().getBoolean("dropSound", false)) drop();
                filter();
            }
            public void afterTextChanged(Editable s) {}
        });
        drawer.addView(search, new LinearLayout.LayoutParams(-1, -2));
        GridView grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setVerticalSpacing(dp(18));
        grid.setPadding(0, dp(12), 0, dp(12));
        grid.setClipToPadding(false);
        adapter = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup p) { return appView(shown.get(i), true); }
        };
        grid.setAdapter(adapter);
        drawer.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
        lp.setMargins(dp(8), dp(8), dp(8), dp(8));
        parent.addView(drawer, lp);
    }

    private void filter() {
        String q = search.getText().toString().toLowerCase(Locale.getDefault()).trim();
        shown.clear();
        for (Apps.App a : apps) {
            if (a.label.toLowerCase(Locale.getDefault()).contains(q)) shown.add(a);
        }
        adapter.notifyDataSetChanged();
    }

    private void openDrawer() {
        home.setVisibility(View.INVISIBLE);
        drawer.setVisibility(View.VISIBLE);
        drawer.setAlpha(0);
        drawer.setTranslationY(dp(160));
        drawer.animate().alpha(1).translationY(0).setDuration(360)
                .setInterpolator(new OvershootInterpolator(.9f)).start();
        search.requestFocus();
        search.postDelayed(() -> {
            if (drawer.getVisibility() != View.VISIBLE) return;
            ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(search, 0);
        }, 200);
    }

    private void closeDrawer() {
        drawer.setVisibility(View.GONE);
        home.setVisibility(View.VISIBLE);
        search.setText("");
        InputMethodManager k = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        k.hideSoftInputFromWindow(search.getWindowToken(), 0);
    }

    private void setMotion(boolean on) {
        sensors.unregisterListener(tilt);
        haveRest = false;
        Sensor s = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (on && !quiet() && s != null) sensors.registerListener(tilt, s, SensorManager.SENSOR_DELAY_UI);
        else wallpaper.shift(0, 0);
    }

    @Override protected void onPause() { super.onPause();
        sensors.unregisterListener(tilt);
        unregisterReceiver(battery);
        unregisterReceiver(saving);
        unregisterReceiver(minute);
        if (video != null) video.pause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        rotateWallpaper();
        // Rebuild the screen when a look setting or the wallpaper has changed.
        String now = look();
        if (!look.isEmpty() && (!look.equals(now) || wallpaperStamp != Wallpaper.file(this).lastModified())) {
            build();
        }
        look = now;
        // Rebuilding icons is slow, so only do it when something has changed.
        if (!signature().equals(loaded)) {
            loadApps();
            loaded = signature();
        }
        setMotion(prefs().getBoolean("motion", true));
        // Posted twice so it runs after the pages have been rebuilt and scrolled.
        pager.post(() -> pager.post(() -> {
            movePages();
        }));
        if (prefs().getBoolean("welcomed", false)) askToNotify();
        registerReceiver(minute, new IntentFilter(Intent.ACTION_TIME_TICK));
        if (video != null) video.play();
        registerReceiver(saving, new IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
        registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        Voice.welcome(this);
        showNews();
        offerCrashReport();
        NotifyService.home = () -> runOnUiThread(this::updateBadges);
        updateBadges();
        Extras.updateWeather(this, this::showStatus);
    }

    // Shown once after installing and after each update.
    private void showNews() {
        if (!prefs().getBoolean("welcomed", false)) return;
        try {
            String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            String seen = prefs().getString("seenVersion", "");
            if (version.equals(seen)) return;
            prefs().edit().putString("seenVersion", version).apply();
            // New users get the guide; people updating get the list of changes.
            if (seen.isEmpty()) howTo();
            else whatsNew();
        } catch (Exception ignored) {}
    }

    // Android 13 and newer need permission before any notification can appear.
    private void askToNotify() {
        if (Build.VERSION.SDK_INT >= 33 && !prefs().getBoolean("asked", false)) {
            prefs().edit().putBoolean("asked", true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 5);
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (controls != null) closeControls();
        else if (drawer.getVisibility() == View.VISIBLE) closeDrawer();
        else if (editing) {
            editing = false;
            render();
        } else {
            pager.goTo(0, true);
        }
    }

    // A home screen should never close on Back.
    @Override
    public void onBackPressed() {
        if (controls != null) closeControls();
        else if (drawer.getVisibility() == View.VISIBLE) closeDrawer();
        else if (editing) {
            editing = false;
            render();
        }
    }

    private android.media.AudioTrack dropTrack;

    /** A short rising tone, like a drop of water. Silent when the phone is. */
    @SuppressWarnings("deprecation")
    private void drop() {
        android.media.AudioManager audio = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (audio.getRingerMode() != android.media.AudioManager.RINGER_MODE_NORMAL) return;
        try {
            if (dropTrack == null) {
                int rate = 22050, length = rate / 14;
                short[] wave = new short[length];
                double phase = 0;
                for (int i = 0; i < length; i++) {
                    double t = (double) i / length;
                    phase += 2 * Math.PI * (600 + 900 * t * t) / rate;
                    wave[i] = (short) (Math.sin(phase) * Math.sin(Math.PI * t) * 7000);
                }
                dropTrack = new android.media.AudioTrack(android.media.AudioManager.STREAM_SYSTEM, rate,
                        android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT,
                        length * 2, android.media.AudioTrack.MODE_STATIC);
                dropTrack.write(wave, 0, length);
            } else {
                dropTrack.stop();
                dropTrack.reloadStaticData();
            }
            dropTrack.play();
        } catch (IllegalStateException | IllegalArgumentException ignored) {
            dropTrack = null;
        }
    }
}
