package com.liquid.launcher;

import android.content.Context;
import android.graphics.*;
import android.text.format.DateFormat;
import android.view.View;

/** Tall digits that look moulded from clear glass, with a rainbow rim. */
class GlassClock extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();
    private final Matrix fit = new Matrix();
    private final float density;

    private final int tint;
    String format; // overrides hours and minutes, for the stacked style

    GlassClock(Context c, int tint) {
        super(c);
        this.tint = tint & 0x00FFFFFF;
        density = getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        String time = DateFormat.format(format != null ? format
                        : DateFormat.is24HourFormat(getContext()) ? "HH:mm" : "hh:mm",
                System.currentTimeMillis()).toString();
        paint.reset();
        paint.setAntiAlias(true);
        paint.setTextSize(200);
        paint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        paint.getTextPath(time, 0, time.length(), 0, 0, path);
        path.computeBounds(box, true);
        // Stretch the digits to fill the space; the rim keeps an even thickness.
        float edge = 6 * density;
        fit.setRectToRect(box, new RectF(edge, edge, w - edge, h - edge), Matrix.ScaleToFit.FILL);
        path.transform(fit);
        paint.setStrokeJoin(Paint.Join.ROUND);

        // Clear body, brighter at the top.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0x99000000 | tint, 0x40000000 | tint, 0x73000000 | tint}, null, Shader.TileMode.CLAMP));
        paint.setShadowLayer(10 * density, 0, 4 * density, 0x33000000);
        canvas.drawPath(path, paint);
        paint.clearShadowLayer();

        // Colours split at the rim, like light through a prism.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3.5f * density);
        paint.setColor(0xFF000000);
        paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFFFFB7C5, 0xFFFFFFFF, 0xFF9EE7F5, 0xFFD3BCFF, 0xFFFFFFFF, 0xFFFFC9A8},
                null, Shader.TileMode.CLAMP));
        canvas.drawPath(path, paint);
        paint.setShader(null);
        paint.setStrokeWidth(density);
        paint.setColor(0xE6FFFFFF);
        canvas.drawPath(path, paint);
        postInvalidateDelayed(1000 - System.currentTimeMillis() % 1000);
    }
}
