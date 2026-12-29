package com.liquid.launcher;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import java.util.*;

/** Reads installed apps, styles their icons and opens them. */
class Apps {
    static class App {
        String label, pkg, cls, group = "Other";
        Drawable icon;
        boolean game;
        String key() { return pkg + "/" + cls; }
    }

    static android.view.View source;

    static final String SETTINGS = "settings", ASSISTANT = "assistant", GAMES = "games", NOTICES = "notices", RECORDER = "recorder", MUSIC = "music",
            SCREENTIME = "screentime", STRIKE3D = "strike3d";

    // Drawn icons are kept, so coming back to the home screen doesn't redraw every one.
    private static final Map<String, Drawable> drawn = new HashMap<>();
    private static String drawnFor = "";

    @SuppressWarnings("deprecation")
    static List<App> load(Base c, boolean includeHidden) {
        List<App> apps = new ArrayList<>();
        PackageManager pm = c.getPackageManager();
        Set<String> hidden = c.set("hidden"), myGames = c.set("games");
        String style = "" + c.prefs().getBoolean("glass", true) + c.prefs().getBoolean("tint", false)
                + c.accent() + c.prefs().getInt("shape", 0) + c.dark() + c.dp(64) + c.prefs().getBoolean("neon", false);
        if (!style.equals(drawnFor)) {
            drawn.clear();
            drawnFor = style;
        }
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
            if (r.activityInfo.packageName.equals(c.getPackageName())) continue;
            App a = new App();
            a.pkg = r.activityInfo.packageName;
            a.cls = r.activityInfo.name;
            if (!includeHidden && hidden.contains(a.key())) continue;
            a.label = r.loadLabel(pm).toString();
            a.label = c.prefs().getString("name_" + a.key(), a.label);
            // The install path changes when an app is updated, so a new icon is picked up.
            String id = a.key() + r.activityInfo.applicationInfo.sourceDir;
            Drawable kept = drawn.get(id);
            if (kept == null) drawn.put(id, kept = style(c, r.loadIcon(pm)));
            a.icon = kept;
            ApplicationInfo info = r.activityInfo.applicationInfo;
            boolean marked = (info.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
            if (Build.VERSION.SDK_INT >= 26) {
                if (info.category == ApplicationInfo.CATEGORY_GAME) marked = true;
                else if (info.category == ApplicationInfo.CATEGORY_SOCIAL) a.group = "Social";
                else if (info.category == ApplicationInfo.CATEGORY_AUDIO
                        || info.category == ApplicationInfo.CATEGORY_VIDEO
                        || info.category == ApplicationInfo.CATEGORY_IMAGE) a.group = "Media";
                else if (info.category == ApplicationInfo.CATEGORY_PRODUCTIVITY) a.group = "Work";
                else if (info.category == ApplicationInfo.CATEGORY_MAPS) a.group = "Travel";
                else if (info.category == ApplicationInfo.CATEGORY_NEWS) a.group = "News";
            }
            // Your own choice in Game Space beats what the app says about itself.
            a.game = myGames.contains(a.key()) || (marked && !c.set("notgames").contains(a.key()));
            if (a.game) a.group = "Games";
            apps.add(a);
        }
        apps.add(own(c, SETTINGS, "Launcher Settings", "\u2699\uFE0E", 0xFF8E8E93));
        apps.add(own(c, ASSISTANT, "Assistant", "\u2726", 0xFF5E5CE6));
        apps.add(own(c, GAMES, "Game Space", "\u25B6\uFE0E", 0xFFFF375F));
        apps.add(own(c, NOTICES, "Notifications", "\u25C9", 0xFFFF9F0A));
        apps.add(strike(c));
        apps.add(own(c, RECORDER, "Screen Recorder", "\u25CF", 0xFFFF3B30));
        apps.add(own(c, MUSIC, "Liquid Music", "\u266B", 0xFFFF2D75));
        apps.add(own(c, SCREENTIME, "Screen Time", "\u231B", 0xFF30B0C7));
        Collections.sort(apps, (x, y) -> x.label.compareToIgnoreCase(y.label));
        return apps;
    }

    /** The game's own badge: a glowing sight over a night sky, stamped 3D. */
    private static App strike(Base c) {
        App a = own(c, STRIKE3D, "Glass Strike 3D", "", 0xFF141432);
        int size = c.dp(60);
        float u = size / 100f;
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, size, size,
                new int[]{0xFF2A1B6B, 0xFF141432, 0xFF7A1F5C}, null, Shader.TileMode.CLAMP));
        canvas.drawPaint(p);
        p.setShader(new RadialGradient(50 * u, 46 * u, 46 * u, 0xAA32D7FF, 0x0032D7FF, Shader.TileMode.CLAMP));
        canvas.drawCircle(50 * u, 46 * u, 46 * u, p);
        p.setShader(null);

        // The sight: a ring with four marks.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(6 * u);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(Color.WHITE);
        canvas.drawCircle(50 * u, 46 * u, 27 * u, p);
        canvas.drawLine(50 * u, 9 * u, 50 * u, 27 * u, p);
        canvas.drawLine(50 * u, 65 * u, 50 * u, 72 * u, p);
        canvas.drawLine(13 * u, 46 * u, 31 * u, 46 * u, p);
        canvas.drawLine(69 * u, 46 * u, 87 * u, 46 * u, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFF453A);
        canvas.drawCircle(50 * u, 46 * u, 7 * u, p);

        // Raised lettering.
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(30 * u);
        for (int deep = 4; deep >= 0; deep--) {
            p.setColor(deep == 0 ? 0xFFFFD34E : 0xFF9A4A00);
            canvas.drawText("3D", (50 + deep * .8f) * u, (92 + deep * .8f) * u, p);
        }
        a.icon = style(c, new BitmapDrawable(c.getResources(), b));
        return a;
    }

    private static App own(Base c, String cls, String label, String glyph, int color) {
        App a = new App();
        a.pkg = c.getPackageName();
        a.cls = cls;
        a.label = label;
        a.group = "Launcher";
        int size = c.dp(60);
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        canvas.drawPaint(p);
        p.setColor(Color.WHITE);
        p.setTextSize(size * .6f);
        p.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(glyph, size / 2f, size / 2f - (p.ascent() + p.descent()) / 2, p);
        a.icon = style(c, new BitmapDrawable(c.getResources(), b));
        return a;
    }

    /** Gives every icon the chosen shape and, if wanted, a single colour tint. */
    private static Drawable style(Base c, Drawable source) {
        int size = c.dp(64);
        Bitmap art = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(art);
        boolean glass = c.prefs().getBoolean("glass", true);
        boolean layered = false;
        if (Build.VERSION.SDK_INT >= 26 && source instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable icon = (AdaptiveIconDrawable) source;
            int extra = size / 4;
            layered = true;
            // A see-through backing with a solid symbol reads as coloured glass.
            if (glass && icon.getBackground() != null) icon.getBackground().mutate().setAlpha(165);
            for (Drawable layer : new Drawable[]{icon.getBackground(), icon.getForeground()}) {
                if (layer == null) continue;
                layer.setBounds(-extra, -extra, size + extra, size + extra);
                layer.draw(canvas);
            }
        } else {
            source.setBounds(0, 0, size, size);
            source.draw(canvas);
            // Icons with see-through edges are placed on a white tile so they match.
            int edge = size / 14, mid = size / 2;
            if (Color.alpha(art.getPixel(edge, mid)) < 40 || Color.alpha(art.getPixel(mid, edge)) < 40) {
                art.eraseColor(Color.WHITE);
                int in = size / 9;
                source.setBounds(in, in, size - in, size - in);
                source.draw(canvas);
            }
        }
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas result = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        if (c.prefs().getBoolean("tint", false)) {
            ColorMatrix grey = new ColorMatrix();
            grey.setSaturation(0);
            int t = c.accent();
            ColorMatrix colour = new ColorMatrix();
            colour.setScale(Color.red(t) / 255f, Color.green(t) / 255f, Color.blue(t) / 255f, 1);
            grey.postConcat(colour);
            paint.setColorFilter(new ColorMatrixColorFilter(grey));
        }
        int shape = c.prefs().getInt("shape", 0);
        float radius = shape == 1 ? size / 2f : shape == 2 ? size * .05f : size * .23f;
        if (glass && c.dark()) {
            obsidian(result, art, paint.getColorFilter(), size, radius);
            if (c.prefs().getBoolean("neon", false)) neon(result, c.accent(), size, radius);
            return new BitmapDrawable(c.getResources(), out);
        }
        if (glass && !layered) paint.setAlpha(210);
        result.drawRoundRect(new RectF(0, 0, size, size), radius, radius, paint);
        if (glass) {
            Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
            // Soft light across the top and a faint glow along the bottom.
            shine.setShader(new LinearGradient(0, 0, 0, size,
                    new int[]{0x99FFFFFF, 0x22FFFFFF, 0x00FFFFFF, 0x44FFFFFF},
                    new float[]{0, .45f, .7f, 1}, Shader.TileMode.CLAMP));
            result.drawRoundRect(new RectF(0, 0, size, size), radius, radius, shine);
            // Bright rim, strongest at two opposite corners.
            float width = size * .035f, half = width / 2;
            shine.setStyle(Paint.Style.STROKE);
            shine.setStrokeWidth(width);
            shine.setShader(new LinearGradient(0, 0, size, size,
                    new int[]{0xF2FFFFFF, 0x26FFFFFF, 0xB3FFFFFF}, null, Shader.TileMode.CLAMP));
            result.drawRoundRect(new RectF(half, half, size - half, size - half),
                    radius - half, radius - half, shine);
        }
        if (c.prefs().getBoolean("neon", false)) neon(result, c.accent(), size, radius);
        return new BitmapDrawable(c.getResources(), out);
    }

    /** A glowing edge: wide faint light under a fine bright line. */
    private static void neon(Canvas canvas, int colour, int size, float radius) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        float[][] passes = {{.16f, 45}, {.10f, 80}, {.045f, 255}};
        for (float[] pass : passes) {
            float width = size * pass[0], half = width / 2;
            p.setStrokeWidth(width);
            p.setColor(colour);
            p.setAlpha((int) pass[1]);
            canvas.drawRoundRect(new RectF(half, half, size - half, size - half),
                    Math.max(0, radius - half), Math.max(0, radius - half), p);
        }
    }

    /** Black glass icon: the art is lit from inside and fades into the dark at its edges. */
    private static void obsidian(Canvas canvas, Bitmap art, ColorFilter filter, int size, float radius) {
        RectF all = new RectF(0, 0, size, size);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xF206060A);
        canvas.drawRoundRect(all, radius, radius, p);

        int colour = dominant(art, filter) & 0x00FFFFFF;
        p.setColor(0xFF000000);
        p.setShader(new RadialGradient(size / 2f, size * .72f, size * .7f,
                0x99000000 | colour, colour, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(all, radius, radius, p);

        Shader picture = new BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Shader light = new RadialGradient(size / 2f, size / 2f, size * .66f,
                new int[]{0xFF000000, 0xD0000000, 0x18000000},
                new float[]{0, .55f, 1}, Shader.TileMode.CLAMP);
        p.setShader(new ComposeShader(picture, light, PorterDuff.Mode.DST_IN));
        p.setColorFilter(filter);
        canvas.drawRoundRect(all, radius, radius, p);
        p.setColorFilter(null);

        // Refracted rim in the app's own colour, with one white glint.
        float width = size * .03f, half = width / 2;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setShader(new LinearGradient(0, 0, size, size,
                new int[]{0xCCFFFFFF, 0x22000000 | colour, 0x11FFFFFF, 0xFF000000 | colour},
                new float[]{0, .3f, .65f, 1}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(half, half, size - half, size - half),
                radius - half, radius - half, p);
    }

    /** The strongest colour in an icon, ignoring whites, greys and blacks. */
    private static int dominant(Bitmap art, ColorFilter filter) {
        Bitmap small = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(filter);
        new Canvas(small).drawBitmap(art, null, new Rect(0, 0, 12, 12), p);
        float r = 0, g = 0, b = 0, total = 0;
        float[] hsv = new float[3];
        for (int x = 0; x < 12; x++) {
            for (int y = 0; y < 12; y++) {
                int pixel = small.getPixel(x, y);
                Color.colorToHSV(pixel, hsv);
                float weight = hsv[1] * hsv[1] * hsv[2] * (Color.alpha(pixel) / 255f);
                r += Color.red(pixel) * weight;
                g += Color.green(pixel) * weight;
                b += Color.blue(pixel) * weight;
                total += weight;
            }
        }
        if (total < .5f) return 0xFF9FB4FF;
        return Color.rgb((int) (r / total), (int) (g / total), (int) (b / total));
    }

    static void open(Base c, App app) {
        if (Extras.blocked(c, app)) {
            c.toast("Focus mode: " + Extras.minutesLeft(c) + " minutes left");
            return;
        }
        if (!app.pkg.equals(c.getPackageName()) && Extras.usedUp(c, app.pkg)) {
            c.toast("You've used today's time for " + app.label);
            return;
        }
        if (c.set("locked").contains(app.key())) c.auth(() -> start(c, app));
        else start(c, app);
    }

    private static void start(Base c, App app) {
        if (app.pkg.equals(c.getPackageName())) {
            Class<?> screen = app.cls.equals(SETTINGS) ? SettingsActivity.class
                    : app.cls.equals(MUSIC) ? MusicActivity.class
                    : app.cls.equals(STRIKE3D) ? Strike3DActivity.class
                    : app.cls.equals(RECORDER) ? RecorderActivity.class
                    : app.cls.equals(NOTICES) ? NotificationsActivity.class
                    : app.cls.equals(SCREENTIME) ? ScreenTimeActivity.class
                    : app.cls.equals(ASSISTANT) ? AssistantActivity.class : GamesActivity.class;
            c.safeStart(new Intent(c, screen));
            return;
        }
        Intent intent = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(app.pkg, app.cls))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        android.view.View from = source;
        source = null;
        try {
            c.startActivity(intent, opening(c, from));
        } catch (Exception e) {
            c.toast("Couldn't open that");
        }
    }

    private static android.os.Bundle opening(Base c, android.view.View from) {
        int effect = c.prefs().getInt("openEffect", 0);
        if (effect == 2) {
            return android.app.ActivityOptions
                    .makeCustomAnimation(c, android.R.anim.fade_in, android.R.anim.fade_out).toBundle();
        }
        if (from == null) return null;
        if (effect == 1 && Build.VERSION.SDK_INT >= 23) {
            return android.app.ActivityOptions
                    .makeClipRevealAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle();
        }
        return android.app.ActivityOptions
                .makeScaleUpAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle();
    }
}
