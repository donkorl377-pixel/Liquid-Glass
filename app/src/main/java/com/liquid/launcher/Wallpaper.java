package com.liquid.launcher;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.io.File;

/** Draws the background (chosen photo or built-in gradient) and keeps a blurred copy. */
public class Wallpaper extends View {
    private Bitmap sharp, blurred;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Rect dst = new Rect();
    final java.util.List<View> panels = new java.util.ArrayList<>();
    boolean dark;
    int[] colors;
    File photoFile; // used instead of the home wallpaper when set
    boolean waves; // soft ribbons across the gradient
    int style;
    int glow;
    private float shiftX, shiftY;

    /** Moves the picture; values run from -1 to 1. */
    void shift(float x, float y) {
        float range = 18 * getResources().getDisplayMetrics().density;
        float nx = x * range, ny = y * range;
        if (Math.abs(nx - shiftX) < 0.7f && Math.abs(ny - shiftY) < 0.7f) return;
        shiftX = nx;
        shiftY = ny;
        redraw();
    }

    void redraw() {
        invalidate();
        for (View v : panels) v.invalidate();
    }

    // Slightly larger than the screen so tilting never shows an edge.
    private void frame() {
        int m = Math.round(18 * getResources().getDisplayMetrics().density);
        dst.set(-m, -m, getWidth() + m, getHeight() + m);
        dst.offset(Math.round(shiftX), Math.round(shiftY));
    }

    public Wallpaper(Context c) { super(c); }

    static File file(Context c) { return new File(c.getFilesDir(), "wallpaper.jpg"); }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) { reload(); }

    void reload() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        // Half resolution keeps memory low on budget phones.
        int bw = Math.max(1, w / 2), bh = Math.max(1, h / 2);
        sharp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(sharp);
        File chosen = photoFile != null && photoFile.exists() ? photoFile : file(getContext());
        Bitmap photo = colors == null && chosen.exists()
                ? BitmapFactory.decodeFile(chosen.getPath()) : null;
        if (photo == null && colors == null) photo = BitmapFactory.decodeResource(getResources(), R.drawable.default_wall);
        if (photo != null) {
            float s = Math.max((float) bw / photo.getWidth(), (float) bh / photo.getHeight());
            Matrix m = new Matrix();
            m.setScale(s, s);
            m.postTranslate((bw - photo.getWidth() * s) / 2, (bh - photo.getHeight() * s) / 2);
            c.drawBitmap(photo, m, paint);
        } else {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            int[] t = colors != null ? colors
                    : new int[]{0xFF1B1464, 0xFF0B3D5C, 0xFFFF5FA2, 0xFF22D3EE, 0xFFFFB347};
            p.setShader(new LinearGradient(0, 0, bw, bh, t[0], t[1], Shader.TileMode.CLAMP));
            c.drawRect(0, 0, bw, bh, p);
            blob(c, bw * .2f, bh * .2f, bw * .7f, t[2]);
            blob(c, bw * .9f, bh * .45f, bw * .8f, t[3]);
            blob(c, bw * .25f, bh * .85f, bw * .8f, t[4]);
            if (waves) {
                ribbon(c, bw, bh, 0x40FFFFFF, .30f);
                ribbon(c, bw, bh, 0x26807890, .55f);
            }
        }
        // Blur by shrinking and re-enlarging in steps: works on every Android version.
        Bitmap small = sharp;
        for (int i = 0; i < 4; i++) {
            small = Bitmap.createScaledBitmap(small,
                    Math.max(1, small.getWidth() / 2), Math.max(1, small.getHeight() / 2), true);
        }
        for (int i = 0; i < 3; i++) {
            small = Bitmap.createScaledBitmap(small, small.getWidth() * 2, small.getHeight() * 2, true);
        }
        blurred = small;
        invalidate();
    }

    private void ribbon(Canvas c, float w, float h, int color, float top) {
        Path path = new Path();
        path.moveTo(0, h * (top + .12f));
        path.cubicTo(w * .5f, h * (top - .12f), w * .3f, h * (top + .28f), w, h * (top + .2f));
        path.lineTo(w, h * (top + .36f));
        path.cubicTo(w * .35f, h * (top + .42f), w * .55f, h * (top + .08f), 0, h * (top + .3f));
        path.close();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        c.drawPath(path, p);
    }

    private void blob(Canvas c, float x, float y, float r, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(x, y, r, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
    }

    void drawBlurred(Canvas c, Paint p) {
        if (blurred == null) return;
        frame();
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        c.drawBitmap(blurred, null, dst, p);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (sharp == null) return;
        frame();
        c.drawBitmap(sharp, null, dst, paint);
        if (dark) c.drawColor(0x8C000000);
    }
}
