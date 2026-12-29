package com.liquid.launcher;

import android.content.Context;
import android.graphics.*;
import android.widget.LinearLayout;

/** A panel that shows a blurred, slightly magnified copy of the wallpaper behind it. */
public class GlassLayout extends LinearLayout {
    private final Wallpaper wallpaper;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();
    private final float radius;
    private final float density;

    boolean bare;
    boolean pale; // frosted white, for dark writing
    boolean crisp; // lock screen glass: clear colour, fine light rim, soft highlight

    public GlassLayout(Context c, Wallpaper w, int radiusDp) {
        super(c);
        wallpaper = w;
        density = getResources().getDisplayMetrics().density;
        radius = radiusDp * density;
        setWillNotDraw(false);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        wallpaper.panels.add(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        wallpaper.panels.remove(this);
        super.onDetachedFromWindow();
    }

    // Near-black glass: colour shows only as an inner glow and light bent at the rim.
    private void drawObsidian(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xE6050509);
        canvas.drawRoundRect(rect, radius, radius, paint);

        int glow = wallpaper.glow & 0x00FFFFFF;
        canvas.save();
        canvas.clipPath(clip);
        paint.setColor(0xFF000000);
        paint.setShader(new RadialGradient(w / 2, h * 1.15f, Math.max(1, Math.max(w * .6f, h)),
                0x55000000 | glow, glow, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        canvas.restore();

        paint.setStyle(Paint.Style.STROKE);
        // A wide faint band and a fine bright line, split into colours like a prism.
        int[] prism = {0x00FFFFFF, 0xFF5CE1FF, 0x00FFFFFF, 0xFFB07CFF, 0x00FFFFFF, 0xFFFF7AB6, 0x00FFFFFF};
        paint.setShader(new LinearGradient(0, 0, w, h, prism, null, Shader.TileMode.CLAMP));
        float[][] passes = {{6, 45}, {1.3f, 210}};
        for (float[] pass : passes) {
            float width = pass[0] * density;
            paint.setStrokeWidth(width);
            paint.setAlpha((int) pass[1]);
            rect.set(width / 2, width / 2, w - width / 2, h - width / 2);
            canvas.drawRoundRect(rect, radius - width / 2, radius - width / 2, paint);
        }
        paint.setShader(null);
        paint.setAlpha(255);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bare) return;
        rect.set(0, 0, getWidth(), getHeight());
        clip.reset();
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW);

        int[] me = new int[2], bg = new int[2];
        getLocationInWindow(me);
        wallpaper.getLocationInWindow(bg);

        canvas.save();
        canvas.clipPath(clip);
        // Magnify around the panel centre to fake refraction.
        canvas.scale(1.12f, 1.12f, getWidth() / 2f, getHeight() / 2f);
        canvas.translate(bg[0] - me[0], bg[1] - me[1]);
        wallpaper.drawBlurred(canvas, paint);
        canvas.restore();

        if (crisp) {
            drawCrisp(canvas);
            return;
        }

        if (wallpaper.dark) {
            drawObsidian(canvas);
            decorate(canvas);
            return;
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, getWidth(), getHeight(),
                wallpaper.dark
                        ? new int[]{0x99101018, 0x77101018, 0x88101018}
                        : new int[]{0x55FFFFFF, 0x18FFFFFF, 0x30FFFFFF}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, radius, radius, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * density);
        paint.setShader(new LinearGradient(0, 0, getWidth(), getHeight(),
                wallpaper.dark
                        ? new int[]{0x77FFFFFF, 0x11FFFFFF, 0x44FFFFFF}
                        : new int[]{0xE6FFFFFF, 0x22FFFFFF, 0x99FFFFFF}, null, Shader.TileMode.CLAMP));
        rect.inset(density, density);
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        decorate(canvas);
    }

    // Layers over the blur: frost for readable text, a highlight sweep, then a 1dp rim.
    private void drawCrisp(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(pale ? 0x66FFFFFF : wallpaper.dark ? 0x66080812 : 0x1AFFFFFF);
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setColor(0xFF000000);
        paint.setShader(new LinearGradient(0, 0, w * .7f, h,
                new int[]{0x4DFFFFFF, 0x0DFFFFFF, 0x00FFFFFF, 0x1FFFFFFF},
                new float[]{0, .35f, .7f, 1}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density);
        paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0x99FFFFFF, 0x59FFFFFF, 0x99FFFFFF}, null, Shader.TileMode.CLAMP));
        rect.inset(density / 2, density / 2);
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    // The chosen glass style, laid over the basic panel.
    private void decorate(Canvas canvas) {
        int style = wallpaper.style;
        if (style == 0) return;
        rect.set(0, 0, getWidth(), getHeight());
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        if (style == 1) paint.setColor(0x4DFFFFFF);
        else if (style == 2) paint.setColor(0x80000000);
        else if (style == 3) paint.setColor(0x55000000 | (wallpaper.glow & 0x00FFFFFF));
        if (style < 4) canvas.drawRoundRect(rect, radius, radius, paint);
        else {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3 * density);
            paint.setColor(0xFFFFFFFF);
            paint.setShader(new LinearGradient(0, 0, getWidth(), getHeight(),
                    new int[]{0xFFFF5F6D, 0xFFFFC371, 0xFF47E891, 0xFF38D9FF, 0xFFB07CFF, 0xFFFF5FA2},
                    null, Shader.TileMode.CLAMP));
            rect.inset(1.5f * density, 1.5f * density);
            canvas.drawRoundRect(rect, radius, radius, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
        }
        paint.setColor(0xFF000000);
    }
}
