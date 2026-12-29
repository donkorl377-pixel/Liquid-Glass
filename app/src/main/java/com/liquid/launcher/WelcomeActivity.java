package com.liquid.launcher;

import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.graphics.drawable.GradientDrawable;

/** First-run setup: default launcher, permissions, then style. */
public class WelcomeActivity extends Base {
    private static final int LAST = 4;
    private int step, shown = -1;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) step = state.getInt("step");
        Voice.welcome(this);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("step", step);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        render();
    }

    @Override
    public void onBackPressed() {
        if (step > 0) {
            step--;
            render();
        }
    }

    private boolean isDefault() {
        ResolveInfo r = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && getPackageName().equals(r.activityInfo.packageName);
    }

    private boolean granted(String permission) {
        return Build.VERSION.SDK_INT < 23
                || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void chooseDefault() {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager roles = (RoleManager) getSystemService(ROLE_SERVICE);
            if (roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 12);
                return;
            }
        }
        safeStart(new Intent(Build.VERSION.SDK_INT >= 24
                ? Settings.ACTION_HOME_SETTINGS : Settings.ACTION_SETTINGS));
    }

    static final String DEVELOPER = "Lawrence";
    static final String EMAIL = "donkorl377@gmail.com";
    private static final int[] BACKDROP = {0xFF12102E, 0xFF05202E, 0xFF8B5CF6, 0xFF22D3EE, 0xFFFF5F9E};
    private Wallpaper wallpaper;
    private LinearLayout panel;

    private TextView glass(String words, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(words);
        t.setTextSize(16);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0x66FFFFFF, 0x1AFFFFFF, 0x40FFFFFF});
        g.setCornerRadius(dp(26));
        g.setStroke(dp(1), 0x99FFFFFF);
        t.setBackground(g);
        t.setOnClickListener(click);
        return t;
    }

    private void button(String words, View.OnClickListener click) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        panel.addView(glass(words, click), lp);
    }

    private TextView line(String words, int size) {
        TextView t = new TextView(this);
        t.setText(words);
        t.setTextSize(size);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(4), 0, dp(8));
        panel.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    private void render() {
        String[] titles = {"Welcome", "Default launcher", "Storage", "Notifications", "Your style"};
        String[] badges = {"\u2726", "\u2302", "\u25A3", "\u25C9", "\u273F"};
        wallpaper = new Wallpaper(this);
        wallpaper.colors = BACKDROP;
        wallpaper.glow = accent();
        wallpaper.style = prefs().getInt("glassStyle", 0);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);
        page.setPadding(dp(20), dp(24), dp(20), dp(24));

        TextView badge = glass(badges[step], v -> {});
        badge.setTextSize(44);
        badge.setPadding(0, 0, 0, 0);
        page.addView(badge, new LinearLayout.LayoutParams(dp(104), dp(104)));

        panel = new GlassLayout(this, wallpaper, 36);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(22), dp(20), dp(20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(22);
        page.addView(panel, lp);
        line(titles[step], 28);

        if (step == 0) {
            line("A liquid glass home screen with its own music player, tools and style.", 16);
            line("Developed by " + DEVELOPER + "\nIssues: " + EMAIL, 13);
        } else if (step == 1) {
            line("Make this your home screen, so the Home button brings you here.", 15);
            button(isDefault() ? "\u2713  Set as default" : "Set as default", v -> chooseDefault());
        } else if (step == 2) {
            line("Lets the launcher use your pictures, videos and music.", 15);
            String[] wanted = Build.VERSION.SDK_INT >= 33
                    ? new String[]{"android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO",
                            "android.permission.READ_MEDIA_AUDIO"}
                    : new String[]{"android.permission.READ_EXTERNAL_STORAGE"};
            button(granted(wanted[0]) ? "\u2713  Storage allowed" : "Allow storage", v -> {
                if (Build.VERSION.SDK_INT >= 23) requestPermissions(wanted, 4);
            });
        } else if (step == 3) {
            line("Alerts tell you about updates. Notification access is only for the notification panel.", 15);
            boolean alerts = Build.VERSION.SDK_INT < 33 || granted("android.permission.POST_NOTIFICATIONS");
            button(alerts ? "\u2713  Alerts allowed" : "Allow alerts", v -> {
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 5);
                }
            });
            String access = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
            boolean listening = access != null && access.contains(getPackageName() + "/");
            button(listening ? "\u2713  Notification access on" : "Notification access (optional)",
                    v -> safeStart(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")));
        } else {
            choice("Theme", "theme", THEMES);
            choice("Clock", "clock", CLOCKS);
            choice("Glass", "glassStyle", new String[]{"Clear", "Frosted", "Smoke", "Tinted", "Rainbow"});
            choice("Colour", "accent", ACCENT_NAMES);
            choice("Icons", "shape", new String[]{"Rounded", "Circle", "Square"});
        }

        StringBuilder dots = new StringBuilder();
        for (int i = 0; i <= LAST; i++) dots.append(i == step ? "\u25CF  " : "\u25CB  ");
        TextView progress = line(dots.toString().trim(), 11);
        progress.setPadding(0, dp(16), 0, 0);
        button(step == LAST ? "Get started" : "Continue", v -> {
            if (step < LAST) {
                step++;
                render();
            } else {
                prefs().edit().putBoolean("welcomed", true).putBoolean("asked", true).apply();
                finish();
            }
        });

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        scroll.addView(page);
        // The glass must redraw as it moves over the background.
        scroll.getViewTreeObserver().addOnScrollChangedListener(() -> wallpaper.redraw());
        FrameLayout root = new FrameLayout(this);
        root.addView(wallpaper);
        root.addView(scroll);
        setContentView(root);
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0xFF000000);

        // Each new step floats up into place.
        if (step != shown) {
            shown = step;
            page.setAlpha(0);
            page.setTranslationY(dp(60));
            page.animate().alpha(1).translationY(0).setDuration(450)
                    .setInterpolator(new OvershootInterpolator(1.1f)).start();
        }
    }

    private void choice(String name, String key, String[] options) {
        int current = prefs().getInt(key, 0);
        button(name + ":  " + options[current], v -> dialog().setTitle(name)
                .setSingleChoiceItems(options, current, (d, which) -> {
                    prefs().edit().putInt(key, which).apply();
                    d.dismiss();
                    render();
                })
                .show());
    }
}
