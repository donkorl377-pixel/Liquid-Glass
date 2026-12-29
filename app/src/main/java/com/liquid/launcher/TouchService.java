package com.liquid.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import java.util.Set;

/** A floating button, available over every app, with common phone actions. */
public class TouchService extends AccessibilityService {
    static final String[] ACTIONS = {"Back", "Home", "Recent", "Alerts", "Controls", "Vol +", "Vol -", "Mute",
            "Lock", "Capture", "Record", "Torch", "Split", "Assistant", "Notices", "Power"};
    static final String[] COLOURS = {"White", "Accent", "Black", "Rainbow"};
    static TouchService live;
    private WindowManager windows;
    private View button, panel, edge;
    private WindowManager.LayoutParams place;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable fade = () -> { if (button != null) button.setAlpha(idle()); };
    private float downX, downY;
    private int startX, startY;
    private boolean moved, held, torchOn;
    private Runnable hold;
    private SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener watch = (p, key) -> {
        if (key != null && key.startsWith("touch")) restyle();
    };

    private final android.content.BroadcastReceiver screenOff = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            front = null;
            handler.removeCallbacks(limitCheck);
            AudioManager audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            // Never cover a phone call.
            if (getSharedPreferences("launcher", MODE_PRIVATE).getBoolean("lockScreen", false)
                    && audio.getMode() == AudioManager.MODE_NORMAL) {
                open(new Intent(TouchService.this, LockActivity.class));
            }
        }
    };
    private boolean listening;
    private String front;
    // While an app with a limit is open, look every half minute whether its time is up.
    private final Runnable limitCheck = new Runnable() {
        @Override public void run() {
            if (front == null) return;
            if (Extras.usedUp(TouchService.this, front)) {
                front = null;
                performGlobalAction(GLOBAL_ACTION_HOME);
                Toast.makeText(TouchService.this, "Today's time for that app is used up",
                        Toast.LENGTH_LONG).show();
            } else handler.postDelayed(this, 30000);
        }
    };

    private int size() {
        int choice = prefs.getInt("touchSize", 0);
        return dp(choice == 1 ? 46 : choice == 2 ? 70 : 56);
    }

    private float idle() {
        int choice = prefs.getInt("touchFade", 0);
        return choice == 1 ? .2f : choice == 2 ? .95f : .45f;
    }

    private GradientDrawable ring() {
        int choice = prefs.getInt("touchColour", 0);
        int accent = Base.ACCENTS[prefs.getInt("accent", 0)] & 0x00FFFFFF;
        int[] fill = choice == 1 ? new int[]{0xFF000000 | accent, 0x99000000 | accent, 0xDD000000 | accent}
                : choice == 2 ? new int[]{0xEE33333A, 0xEE050508, 0xEE22222A}
                : choice == 3 ? new int[]{0xFFFF5F6D, 0xFF47E891, 0xFF38D9FF}
                : new int[]{0xEEFFFFFF, 0x88FFFFFF, 0xCCFFFFFF};
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, fill);
        g.setShape(GradientDrawable.OVAL);
        g.setStroke(dp(8), choice == 2 ? 0x88FFFFFF : 0xAA222228);
        return g;
    }

    // Only offered while Liquid Launcher is the phone's home app.
    private boolean isDefault() {
        android.content.pm.ResolveInfo home = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        return home != null && getPackageName().equals(home.activityInfo.packageName);
    }

    // A slim tab on the right edge: tap it or drag it inwards for the control centre.
    private void edgeHandle() {
        boolean wanted = prefs.getBoolean("touchEdge", true);
        if (!wanted && edge != null) {
            windows.removeView(edge);
            edge = null;
        }
        if (!wanted || edge != null) return;
        FrameLayout grip = new FrameLayout(this);
        GradientDrawable bar = new GradientDrawable();
        bar.setColor(0x99FFFFFF);
        bar.setCornerRadius(dp(3));
        bar.setStroke(1, 0x66000000);
        View line = new View(this);
        line.setBackground(bar);
        grip.addView(line, new FrameLayout.LayoutParams(dp(5), dp(64),
                Gravity.RIGHT | Gravity.CENTER_VERTICAL));
        grip.setContentDescription("Control centre");
        grip.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_UP && isDefault()) {
                open(new Intent(this, ControlActivity.class));
            }
            return true;
        });
        // Stops the Back gesture from taking the swipe.
        if (Build.VERSION.SDK_INT >= 29) {
            grip.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                    v.setSystemGestureExclusionRects(java.util.Collections.singletonList(
                            new android.graphics.Rect(0, 0, r - l, b - t))));
        }
        WindowManager.LayoutParams at = window(dp(18), dp(120));
        at.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
        windows.addView(grip, at);
        edge = grip;
    }

    private void restyle() {
        if (button == null) return;
        edgeHandle();
        place.width = place.height = size();
        button.setBackground(ring());
        button.setAlpha(idle());
        windows.updateViewLayout(button, place);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onServiceConnected() {
        live = this;
        if (!listening) {
            registerReceiver(screenOff, new android.content.IntentFilter(Intent.ACTION_SCREEN_OFF));
            listening = true;
        }
        if (Build.VERSION.SDK_INT < 22 || button != null) return;
        windows = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(watch);
        View v = new View(this);
        v.setBackground(ring());
        v.setContentDescription("Assistive Touch");
        place = window(size(), size());
        place.gravity = Gravity.TOP | Gravity.LEFT;
        place.x = 0;
        place.y = dp(260);
        v.setOnTouchListener((view, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                handler.removeCallbacks(fade);
                view.setAlpha(1);
                downX = e.getRawX();
                downY = e.getRawY();
                startX = place.x;
                startY = place.y;
                moved = false;
                held = false;
                hold = () -> {
                    int choice = prefs.getInt("touchHold", 0);
                    if (moved || choice == 3) return;
                    held = true;
                    act(choice == 0 ? 9 : choice == 1 ? 8 : 1);
                };
                handler.postDelayed(hold, 550);
            } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                if (Math.abs(dx) > dp(8) || Math.abs(dy) > dp(8)) {
                    moved = true;
                    handler.removeCallbacks(hold);
                }
                if (moved) {
                    place.x = startX + (int) dx;
                    place.y = startY + (int) dy;
                    windows.updateViewLayout(view, place);
                }
            } else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                handler.removeCallbacks(hold);
                if (!moved && e.getAction() == MotionEvent.ACTION_UP) {
                    if (!held) openPanel();
                } else {
                    int width = getResources().getDisplayMetrics().widthPixels;
                    place.x = place.x + size() / 2 < width / 2 ? 0 : width - size();
                    windows.updateViewLayout(view, place);
                }
                handler.postDelayed(fade, 2500);
            }
            return true;
        });
        windows.addView(v, place);
        button = v;
        edgeHandle();
        v.setAlpha(1);
        handler.postDelayed(fade, 2500);
    }

    private WindowManager.LayoutParams window(int w, int h) {
        return new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
    }

    private void openPanel() {
        if (panel != null) return;
        FrameLayout shade = new FrameLayout(this);
        shade.setBackgroundColor(0x33000000);
        shade.setOnClickListener(v -> closePanel());

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClickable(true);
        box.setPadding(dp(8), dp(12), dp(8), dp(12));
        GradientDrawable back = new GradientDrawable();
        back.setColor(0xEE1C1C22);
        back.setCornerRadius(dp(30));
        back.setStroke(dp(1), 0x66FFFFFF);
        box.setBackground(back);

        String[] names = ACTIONS.clone();
        if (RecordService.running) names[10] = "Stop rec";
        String[] glyphs = {"\u25C0", "\u25CF", "\u25A3", "\u2709", "\u2630", "\u2795", "\u2796", "\u2298",
                "\u25CE", "\u2702", "\u23FA", "\u2600", "\u25EB", "\u2726", "\u25C9", "\u23FB"};
        Set<String> chosen = prefs.getStringSet("touchActions", null);
        LinearLayout row = null;
        int choice = prefs.getInt("touchColumns", 0);
        int columns = choice == 1 ? 3 : choice == 2 ? 5 : 4;
        int wide = Math.min(dp(76), (getResources().getDisplayMetrics().widthPixels - dp(32)) / columns);
        int shown = 0;
        for (int i = 0; i < names.length; i++) {
            if (chosen != null && !chosen.contains(String.valueOf(i))) continue;
            if (shown++ % columns == 0) {
                row = new LinearLayout(this);
                box.addView(row);
            }
            TextView t = new TextView(this);
            t.setText(glyphs[i] + "\n" + names[i]);
            t.setTextColor(Color.WHITE);
            t.setTextSize(12);
            t.setGravity(Gravity.CENTER);
            final int which = i;
            t.setOnClickListener(v -> act(which));
            row.addView(t, new LinearLayout.LayoutParams(wide, dp(70)));
        }
        TextView setup = new TextView(this);
        setup.setText("\u2699  Assistive Touch settings");
        setup.setTextColor(Color.WHITE);
        setup.setGravity(Gravity.CENTER);
        setup.setPadding(0, dp(10), 0, dp(4));
        setup.setOnClickListener(v -> {
            closePanel();
            open(new Intent(this, SettingsActivity.class).putExtra("to", "touch"));
        });
        box.addView(setup, new LinearLayout.LayoutParams(-1, -2));
        shade.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        windows.addView(shade, window(-1, -1));
        panel = shade;
    }

    private void closePanel() {
        if (panel != null) windows.removeView(panel);
        panel = null;
    }

    private void act(int which) {
        closePanel();
        AudioManager audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (which == 0) performGlobalAction(GLOBAL_ACTION_BACK);
        else if (which == 1) performGlobalAction(GLOBAL_ACTION_HOME);
        else if (which == 2) performGlobalAction(GLOBAL_ACTION_RECENTS);
        else if (which == 3) performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
        else if (which == 4) performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
        else if (which <= 7) {
            int change = which == 5 ? AudioManager.ADJUST_RAISE : which == 6 ? AudioManager.ADJUST_LOWER
                    : Build.VERSION.SDK_INT >= 23 ? AudioManager.ADJUST_TOGGLE_MUTE : AudioManager.ADJUST_LOWER;
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, change, AudioManager.FLAG_SHOW_UI);
        } else if (which == 10) {
            open(new Intent(this, RecordNowActivity.class));
        } else if (which == 11) torch();
        else if (which == 12) {
            if (Build.VERSION.SDK_INT >= 24) performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN);
        } else if (which == 13) open(new Intent(this, AssistantActivity.class));
        else if (which == 14) open(new Intent(this, NotificationsActivity.class));
        else if (which == 15) performGlobalAction(GLOBAL_ACTION_POWER_DIALOG);
        else if (Build.VERSION.SDK_INT < 28) {
            Toast.makeText(this, "Needs Android 9 or newer", Toast.LENGTH_SHORT).show();
        } else if (which == 8) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        else {
            // Hide the button so it isn't in the screenshot.
            button.setVisibility(View.GONE);
            handler.postDelayed(() -> performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT), 400);
            handler.postDelayed(() -> { if (button != null) button.setVisibility(View.VISIBLE); }, 1500);
        }
    }

    private void open(Intent i) {
        startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void torch() {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            CameraManager camera = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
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
            Toast.makeText(this, "Couldn't use the torch", Toast.LENGTH_SHORT).show();
        }
    }

    // Only the name of the app in front is looked at, never what is on the screen.
    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        CharSequence name = event.getPackageName();
        if (name == null) return;
        String app = name.toString();
        boolean limited = !app.equals(getPackageName()) && Extras.limit(this, app) > 0;
        // Keyboards and pop-ups aren't apps you switched to.
        if (!limited && getPackageManager().getLaunchIntentForPackage(app) == null) return;
        front = limited ? app : null;
        handler.removeCallbacks(limitCheck);
        if (limited) handler.postDelayed(limitCheck, 1000);
    }

    @Override public void onInterrupt() {}

    @Override
    public boolean onUnbind(Intent intent) {
        live = null;
        if (listening) unregisterReceiver(screenOff);
        listening = false;
        handler.removeCallbacksAndMessages(null);
        closePanel();
        if (button != null) windows.removeView(button);
        button = null;
        if (edge != null) windows.removeView(edge);
        edge = null;
        return super.onUnbind(intent);
    }
}
