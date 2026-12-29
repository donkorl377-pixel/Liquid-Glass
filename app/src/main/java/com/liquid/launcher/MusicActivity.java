package com.liquid.launcher;

import android.app.DownloadManager;
import android.content.ContentUris;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

/** The music player: now playing, song list, equalizer and themes, all on glass. */
public class MusicActivity extends Base {
    private static final String[] THEMES_NAMES = {"Aurora", "Sunset", "Ocean", "Midnight", "Rose", "My wallpaper"};
    // Top and bottom of the background, then three pools of light.
    private static final int[][] THEME_COLOURS = {
            {0xFF10122B, 0xFF062A2E, 0xFF7C5CFF, 0xFF22D3EE, 0xFF34D399},
            {0xFF2B0F2E, 0xFF3A1508, 0xFFFF5F6D, 0xFFFFC371, 0xFF8B5CF6},
            {0xFF04162B, 0xFF022F3D, 0xFF0EA5E9, 0xFF2DD4BF, 0xFF1D4ED8},
            {0xFF000000, 0xFF0A0A14, 0xFF312E81, 0xFF1E293B, 0xFF4C1D95},
            {0xFF2A0A1C, 0xFF1F1030, 0xFFFF7AB6, 0xFFF9A8D4, 0xFFC084FC},
            null};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Wallpaper wallpaper;
    private ImageView art;
    private TextView title, artist, time, play, shuffle, repeat;
    private SeekBar seek;
    private GlassLayout body, now;
    private String query = "";
    private String message = "Search free music from the Internet Archive";
    private final java.util.List<String[]> found = new java.util.ArrayList<>();
    private int tab;
    private long shownArt = -1;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            progress();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        build();
        awake();
        if (!allowed() && Build.VERSION.SDK_INT >= 23) requestPermissions(new String[]{permission()}, 6);
    }

    @Override
    protected void onResume() {
        super.onResume();
        MusicService.shuffle = prefs().getBoolean("musicShuffle", false);
        MusicService.repeat = prefs().getBoolean("musicRepeat", false);
        load();
        MusicService.changed = this::refresh;
        show();
        refresh();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        MusicService.changed = null;
        handler.removeCallbacks(tick);
        super.onPause();
    }

    private String permission() {
        return Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_AUDIO"
                : "android.permission.READ_EXTERNAL_STORAGE";
    }

    private boolean allowed() {
        return Build.VERSION.SDK_INT < 23
                || checkSelfPermission(permission()) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        load();
        show();
    }

    private void load() {
        if (!allowed()) return;
        long playing = MusicService.current >= 0 && MusicService.current < MusicService.songs.size()
                ? MusicService.songs.get(MusicService.current).id : -1;
        MusicService.songs.clear();
        MusicService.current = -1;
        try (Cursor c = getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
                        MediaStore.Audio.Media.ARTIST},
                prefs().getBoolean("musicShort", false)
                        ? MediaStore.Audio.Media.DURATION + " > 30000" : null, null, order())) {
            while (c != null && c.moveToNext()) {
                MusicService.Song s = new MusicService.Song();
                s.id = c.getLong(0);
                s.title = c.getString(1);
                s.artist = c.getString(2);
                if (s.id == playing) MusicService.current = MusicService.songs.size();
                MusicService.songs.add(s);
            }
        } catch (Exception e) {
            toast("Couldn't read your music");
        }
    }

    private TextView glassButton(String words, int size, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(words);
        t.setTextSize(size);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(8), dp(8), dp(8));
        t.setBackground(glassShape(22));
        t.setOnClickListener(click);
        return t;
    }

    private TextView words(int size) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private void command(String action, int index) {
        Intent i = new Intent(this, MusicService.class).setAction(action).putExtra("index", index);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
    }

    private void build() {
        int theme = prefs().getInt("musicTheme", 0);
        wallpaper = new Wallpaper(this);
        wallpaper.colors = THEME_COLOURS[theme];
        wallpaper.glow = accent();
        wallpaper.style = prefs().getInt("glassStyle", 0);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(14), dp(10), dp(14), dp(10));
        page.setFitsSystemWindows(true);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = words(20);
        name.setText("Liquid Music");
        name.setGravity(Gravity.LEFT);
        name.setPadding(dp(8), 0, 0, 0);
        top.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        // Three dots open the settings; tapping again goes back to the songs.
        top.addView(glassButton("\u22EE", 20, v -> {
            tab = tab == 5 ? 0 : 5;
            show();
        }), new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-1, -2);
        under.bottomMargin = dp(8);
        page.addView(top, under);

        now = new GlassLayout(this, wallpaper, 34);
        now.setOrientation(LinearLayout.VERTICAL);
        now.setGravity(Gravity.CENTER_HORIZONTAL);
        now.setPadding(dp(16), dp(16), dp(16), dp(14));
        art = new ImageView(this);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setBackground(glassShape(28));
        art.setClipToOutline(true);
        now.addView(art, new LinearLayout.LayoutParams(dp(150), dp(150)));
        title = words(20);
        artist = words(14);
        time = words(12);
        now.addView(title, new LinearLayout.LayoutParams(-1, -2));
        now.addView(artist, new LinearLayout.LayoutParams(-1, -2));
        seek = new SeekBar(this);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser && MusicService.live != null) MusicService.live.seek(value);
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        now.addView(seek, new LinearLayout.LayoutParams(-1, dp(32)));
        now.addView(time);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        shuffle = glassButton("\u21C4", 18, v -> {
            MusicService.shuffle = !MusicService.shuffle;
            prefs().edit().putBoolean("musicShuffle", MusicService.shuffle).apply();
            refresh();
        });
        play = glassButton("\u25B6\uFE0E", 26, v -> {
            if (!MusicService.songs.isEmpty()) command("toggle", 0);
        });
        repeat = glassButton("\u21BB", 18, v -> {
            MusicService.repeat = !MusicService.repeat;
            prefs().edit().putBoolean("musicRepeat", MusicService.repeat).apply();
            refresh();
        });
        View[] buttons = {shuffle, glassButton("\u23EE\uFE0E", 20, v -> command("prev", 0)), play,
                glassButton("\u23ED\uFE0E", 20, v -> command("next", 0)), repeat};
        for (View b : buttons) {
            int size = b == play ? dp(64) : dp(48);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMargins(dp(5), dp(8), dp(5), 0);
            controls.addView(b, lp);
        }
        now.addView(controls, new LinearLayout.LayoutParams(-1, -2));
        page.addView(now, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout tabs = new LinearLayout(this);
        String[] names = {"Songs", "Videos", "Online", "EQ", "Theme"};
        for (int i = 0; i < names.length; i++) {
            final int which = i;
            TextView t = glassButton(names[i], 13, v -> {
                tab = which;
                if (which == 0) load();
                show();
                refresh();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1);
            lp.setMargins(dp(4), dp(10), dp(4), dp(10));
            tabs.addView(t, lp);
        }
        page.addView(tabs);

        body = new GlassLayout(this, wallpaper, 30);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(10), dp(10), dp(10), dp(10));
        page.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));

        FrameLayout root = new FrameLayout(this);
        root.addView(wallpaper);
        root.addView(page);
        setContentView(root);
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0xFF000000);
        shownArt = -1;
    }

    private android.graphics.drawable.GradientDrawable glassShape(int radius) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0x55FFFFFF, 0x14FFFFFF, 0x33FFFFFF});
        g.setCornerRadius(dp(radius));
        g.setStroke(dp(1), 0x88FFFFFF);
        return g;
    }

    private void refresh() {
        MusicService.Song s = MusicService.current >= 0 && MusicService.current < MusicService.songs.size()
                ? MusicService.songs.get(MusicService.current) : null;
        title.setText(s == null ? "Nothing playing" : s.title);
        artist.setText(s == null ? "Choose a song below" : s.artist);
        boolean playing = MusicService.live != null && MusicService.live.isPlaying();
        play.setText(playing ? "\u275A\u275A" : "\u25B6\uFE0E");
        shuffle.setAlpha(MusicService.shuffle ? 1 : .5f);
        repeat.setAlpha(MusicService.repeat ? 1 : .5f);
        long id = s == null ? -2 : s.id;
        if (id != shownArt) {
            shownArt = id;
            Bitmap cover = s == null || !prefs().getBoolean("musicArt", true) ? null : cover(s);
            if (cover != null) art.setImageBitmap(cover);
            else art.setImageResource(R.drawable.icon);
        }
        progress();
    }

    private Bitmap cover(MusicService.Song s) {
        MediaMetadataRetriever reader = new MediaMetadataRetriever();
        try {
            reader.setDataSource(this, s.uri());
            byte[] data = reader.getEmbeddedPicture();
            if (data == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            o.inSampleSize = Math.max(1, o.outWidth / 500);
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (Exception e) {
            return null;
        } finally {
            try { reader.release(); } catch (Exception ignored) {}
        }
    }

    private void progress() {
        MusicService m = MusicService.live;
        int at = m == null ? 0 : m.position(), length = m == null ? 0 : m.duration();
        seek.setMax(Math.max(1, length));
        seek.setProgress(at);
        time.setText(clock(at) + " / " + clock(length));
    }

    private String clock(int ms) {
        int s = ms / 1000;
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    private void show() {
        body.removeAllViews();
        // Searching needs the room the player card takes.
        now.setVisibility(tab == 2 ? View.GONE : View.VISIBLE);
        if (tab == 0) songList();
        else if (tab == 1) videoList();
        else if (tab == 2) online();
        else {
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            ScrollView scroll = new ScrollView(this);
            scroll.addView(list);
            body.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
            if (tab == 3) equalizer(list);
            else if (tab == 4) themes(list);
            else options(list);
        }
    }

    private void songList() {
        option(body, "Open any audio or video file", this::openFile);
        if (!allowed() || MusicService.songs.isEmpty()) {
            TextView t = glassButton(allowed() ? "No music found on this phone" : "Allow access to your music",
                    15, v -> {
                        if (!allowed() && Build.VERSION.SDK_INT >= 23) {
                            requestPermissions(new String[]{permission()}, 6);
                        }
                    });
            body.addView(t, new LinearLayout.LayoutParams(-1, dp(52)));
            return;
        }
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setAdapter(new BaseAdapter() {
            public int getCount() { return MusicService.songs.size(); }
            public Object getItem(int i) { return MusicService.songs.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) {
                TextView t = old instanceof TextView ? (TextView) old : words(15);
                MusicService.Song s = MusicService.songs.get(i);
                t.setSingleLine(false);
                t.setMaxLines(2);
                t.setGravity(Gravity.LEFT);
                t.setPadding(dp(14), dp(10), dp(14), dp(10));
                t.setText(s.title + "\n" + s.artist);
                return t;
            }
        });
        list.setOnItemClickListener((parent, view, i, id) -> command("play", i));
        body.addView(list, new LinearLayout.LayoutParams(-1, -1));
    }

    private void heading(LinearLayout list, String s) {
        TextView t = words(13);
        t.setText(s);
        t.setPadding(0, dp(8), 0, dp(2));
        list.addView(t);
    }

    private void equalizer(LinearLayout list) {
        final MusicService m = MusicService.live;
        if (m == null || m.equalizer == null) {
            heading(list, "Play a song first to use the equalizer.");
            return;
        }
        final short bands = m.equalizer.getNumberOfBands();
        final short[] range = m.equalizer.getBandLevelRange();
        LinearLayout presets = new LinearLayout(this);
        String[] names = {"Flat", "Bass", "Vocal", "Treble", "Rock"};
        // Each preset as levels from low to high, between -1 and 1.
        final float[][] shapes = {{0, 0, 0, 0, 0}, {.7f, .45f, 0, 0, 0}, {-.2f, .1f, .55f, .4f, 0},
                {0, 0, 0, .45f, .7f}, {.55f, .2f, -.2f, .25f, .55f}};
        for (int i = 0; i < names.length; i++) {
            final int which = i;
            TextView t = glassButton(names[i], 12, v -> {
                for (int b = 0; b < bands; b++) {
                    int point = bands > 1 ? Math.round(b * 4f / (bands - 1)) : 0;
                    prefs().edit().putInt("eq" + b, (int) (shapes[which][point] * range[1] * .8f)).apply();
                }
                m.applySound();
                show();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1);
            lp.setMargins(dp(2), 0, dp(2), dp(6));
            presets.addView(t, lp);
        }
        list.addView(presets);
        for (short b = 0; b < bands; b++) {
            int hz = m.equalizer.getCenterFreq(b) / 1000;
            heading(list, hz >= 1000 ? (hz / 1000f) + " kHz" : hz + " Hz");
            slider(list, "eq" + b, range[0], range[1], m);
        }
        heading(list, "Bass boost");
        slider(list, "bass", 0, 1000, m);
    }

    private void slider(LinearLayout list, String key, int low, int high, MusicService m) {
        SeekBar bar = new SeekBar(this);
        bar.setMax(high - low);
        bar.setProgress(prefs().getInt(key, 0) - low);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int value, boolean fromUser) {
                if (!fromUser) return;
                prefs().edit().putInt(key, value + low).apply();
                m.applySound();
            }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        list.addView(bar, new LinearLayout.LayoutParams(-1, dp(36)));
    }

    private String order() {
        int sort = prefs().getInt("musicSort", 0);
        if (sort == 1) return MediaStore.Audio.Media.ARTIST + " COLLATE NOCASE";
        if (sort == 2) return MediaStore.Audio.Media.DATE_ADDED + " DESC";
        return MediaStore.Audio.Media.TITLE + " COLLATE NOCASE";
    }

    private void option(LinearLayout list, String words, Runnable action) {
        TextView t = glassButton(words, 15, v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(50));
        lp.bottomMargin = dp(8);
        list.addView(t, lp);
    }

    private void cycle(LinearLayout list, String name, String key, String[] choices, Runnable after) {
        int current = prefs().getInt(key, 0);
        option(list, name + ":  " + choices[current], () -> {
            prefs().edit().putInt(key, (current + 1) % choices.length).apply();
            after.run();
            show();
        });
    }

    private void flip(LinearLayout list, String name, String key, boolean fallback, Runnable after) {
        boolean on = prefs().getBoolean(key, fallback);
        option(list, name + ":  " + (on ? "On" : "Off"), () -> {
            prefs().edit().putBoolean(key, !on).apply();
            after.run();
            show();
        });
    }

    private void awake() {
        int flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (prefs().getBoolean("musicAwake", false)) getWindow().addFlags(flag);
        else getWindow().clearFlags(flag);
    }

    private void options(LinearLayout list) {
        cycle(list, "Sort songs by", "musicSort", new String[]{"Title", "Artist", "Newest"}, () -> {
            load();
            refresh();
        });
        flip(list, "Hide clips under 30 seconds", "musicShort", false, () -> {
            load();
            refresh();
        });
        cycle(list, "Speed", "musicSpeed", new String[]{"1x", "1.25x", "1.5x", "0.75x"}, () -> {
            if (MusicService.live != null) MusicService.live.applySpeed();
        });
        String[] sleep = {"Off", "15 min", "30 min", "60 min"};
        int chosen = MusicService.live == null ? 0 : MusicService.live.sleepChoice;
        option(list, "Sleep timer:  " + sleep[chosen], () -> {
            if (MusicService.live == null) toast("Play a song first");
            else MusicService.live.sleep((chosen + 1) % sleep.length);
            show();
        });
        flip(list, "Album art", "musicArt", true, () -> {
            shownArt = -1;
            refresh();
        });
        flip(list, "Keep screen on", "musicAwake", false, this::awake);
    }

    private void themes(LinearLayout list) {
        int chosen = prefs().getInt("musicTheme", 0);
        for (int i = 0; i < THEMES_NAMES.length; i++) {
            final int which = i;
            TextView t = glassButton((i == chosen ? "\u2713  " : "") + THEMES_NAMES[i], 16, v -> {
                prefs().edit().putInt("musicTheme", which).apply();
                build();
                refresh();
                show();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(50));
            lp.bottomMargin = dp(8);
            list.addView(t, lp);
        }
    }

    // ---- Videos and other files ----

    private void openFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "video/*"});
        try { startActivityForResult(i, 40); }
        catch (Exception e) { toast("No file app found"); }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 40 && result == RESULT_OK && data != null && data.getData() != null) {
            watch(data.getData());
        }
    }

    private void watch(Uri file) {
        if (MusicService.live != null) MusicService.live.pause();
        safeStart(new Intent(this, PlayerActivity.class).setData(file)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }

    private void videoList() {
        String needed = Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_VIDEO"
                : "android.permission.READ_EXTERNAL_STORAGE";
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(needed) != PackageManager.PERMISSION_GRANTED) {
            option(body, "Allow access to your videos",
                    () -> requestPermissions(new String[]{needed}, 7));
            return;
        }
        final java.util.List<String[]> videos = new java.util.ArrayList<>();
        try (Cursor c = getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME},
                null, null, MediaStore.Video.Media.DATE_ADDED + " DESC")) {
            while (c != null && c.moveToNext()) videos.add(new String[]{c.getString(0), c.getString(1)});
        } catch (Exception e) {
            toast("Couldn't read your videos");
        }
        if (videos.isEmpty()) {
            option(body, "No videos found. Open a file", this::openFile);
            return;
        }
        rows(videos, 1, -1, i -> watch(ContentUris.withAppendedId(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, Long.parseLong(videos.get(i)[0]))));
    }

    private interface Pick { void at(int index); }

    // A list showing one or two columns of each entry.
    private void rows(java.util.List<String[]> entries, int first, int second, Pick pick) {
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setAdapter(new BaseAdapter() {
            public int getCount() { return entries.size(); }
            public Object getItem(int i) { return entries.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) {
                TextView t = old instanceof TextView ? (TextView) old : words(15);
                t.setSingleLine(false);
                t.setMaxLines(2);
                t.setGravity(Gravity.LEFT);
                t.setPadding(dp(14), dp(10), dp(14), dp(10));
                String[] e = entries.get(i);
                t.setText(second < 0 ? e[first] : e[first] + "\n" + e[second]);
                return t;
            }
        });
        list.setOnItemClickListener((parent, view, i, id) -> pick.at(i));
        body.addView(list, new LinearLayout.LayoutParams(-1, -1));
    }

    // ---- Free music online ----

    private void online() {
        final EditText box = new EditText(this);
        box.setHint("Song or artist");
        box.setText(query);
        box.setSingleLine(true);
        box.setTextColor(0xFFFFFFFF);
        box.setHintTextColor(0x99FFFFFF);
        box.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        box.setOnEditorActionListener((v, action, event) -> {
            search(box.getText().toString());
            return true;
        });
        body.addView(box, new LinearLayout.LayoutParams(-1, -2));
        option(body, "Search", () -> search(box.getText().toString()));
        TextView note = words(13);
        note.setSingleLine(false);
        note.setText(message);
        body.addView(note, new LinearLayout.LayoutParams(-1, -2));
        rows(found, 1, 2, i -> tracks(found.get(i)[0]));
    }

    private interface Reply { void got(JSONObject data) throws Exception; }

    // Reads JSON from the internet away from the screen's own thread.
    private void fetch(String address, Reply reply) {
        new Thread(() -> {
            try {
                HttpURLConnection link = (HttpURLConnection) new URL(address).openConnection();
                link.setConnectTimeout(15000);
                link.setReadTimeout(20000);
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                try (InputStream in = link.getInputStream()) {
                    byte[] buffer = new byte[8192];
                    for (int n; (n = in.read(buffer)) > 0; ) {
                        bytes.write(buffer, 0, n);
                        if (bytes.size() > 4000000) throw new java.io.IOException("Too big");
                    }
                } finally {
                    link.disconnect();
                }
                JSONObject data = new JSONObject(bytes.toString("UTF-8"));
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    try { reply.got(data); }
                    catch (Exception e) { toast("Couldn't read the reply"); }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    message = "Couldn't connect. Check your internet.";
                    if (!isFinishing() && !isDestroyed() && tab == 2) show();
                });
            }
        }).start();
    }

    private static String first(JSONObject o, String key) {
        Object value = o.opt(key);
        if (value instanceof JSONArray) value = ((JSONArray) value).opt(0);
        return value == null ? "" : value.toString();
    }

    private void search(String words) {
        query = words;
        String clean = words.replaceAll("[^\\p{L}\\p{N} ]", " ").trim();
        if (clean.isEmpty()) return;
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(body.getWindowToken(), 0);
        message = "Searching...";
        found.clear();
        show();
        // Netlabels are record labels that release their music free of charge.
        String address = Uri.parse("https://archive.org/advancedsearch.php").buildUpon()
                .appendQueryParameter("q", "collection:netlabels AND mediatype:audio AND ("
                        + clean.toLowerCase() + ")")
                .appendQueryParameter("fl[]", "identifier")
                .appendQueryParameter("fl[]", "title")
                .appendQueryParameter("fl[]", "creator")
                .appendQueryParameter("sort[]", "downloads desc")
                .appendQueryParameter("rows", "40")
                .appendQueryParameter("output", "json")
                .build().toString();
        fetch(address, data -> {
            JSONArray docs = data.getJSONObject("response").getJSONArray("docs");
            found.clear();
            for (int i = 0; i < docs.length(); i++) {
                JSONObject d = docs.getJSONObject(i);
                found.add(new String[]{d.getString("identifier"), first(d, "title"), first(d, "creator")});
            }
            message = found.isEmpty() ? "Nothing found. Try a style such as jazz or ambient."
                    : "Tap an album to see its songs";
            if (tab == 2) show();
        });
    }

    private void tracks(String album) {
        toast("Loading songs...");
        fetch("https://archive.org/metadata/" + Uri.encode(album), data -> {
            JSONArray files = data.getJSONArray("files");
            final java.util.List<String> names = new java.util.ArrayList<>();
            for (int i = 0; i < files.length(); i++) {
                String name = files.getJSONObject(i).optString("name");
                if (name.toLowerCase().endsWith(".mp3")) names.add(name);
            }
            if (names.isEmpty()) {
                toast("No MP3 songs in this album");
                return;
            }
            dialog().setTitle("Tap a song to download")
                    .setItems(names.toArray(new String[0]), (d, i) -> download(album, names.get(i)))
                    .setNegativeButton("Close", null)
                    .show();
        });
    }

    private void download(String album, String name) {
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 29
                && checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE")
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 8);
            toast("Allow storage, then tap the song again");
            return;
        }
        String file = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\\\:*?\"<>|]", "_");
        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(
                    "https://archive.org/download/" + Uri.encode(album) + "/" + Uri.encode(name, "/")))
                    .setTitle(file)
                    .setMimeType("audio/mpeg")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_MUSIC, "LiquidMusic/" + file);
            ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(request);
            toast("Downloading. It will appear under Songs.");
        } catch (Exception e) {
            toast("Couldn't start the download");
        }
    }
}
