package com.liquid.launcher;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** A glass ring filled to the battery level, with light travelling round it while charging. */
class ChargeRing extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ring = new RectF();
    private final int level, colour;
    private final boolean moving;
    private final float density;

    ChargeRing(Context c, int level, int colour, boolean moving) {
        super(c);
        this.level = level;
        this.colour = colour;
        this.moving = moving;
        density = getResources().getDisplayMetrics().density;
        setContentDescription("Charging, " + level + " percent");
    }

    @Override
    protected void onDraw(Canvas c) {
        float x = getWidth() / 2f, y = getHeight() / 2f;
        float r = Math.min(x, y) - 10 * density;
        ring.set(x - r, y - r, x + r, y + r);
        long now = android.os.SystemClock.uptimeMillis();
        float breathe = moving ? (float) (Math.sin(now / 500.0) + 1) / 2 : 0;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33FFFFFF);
        c.drawCircle(x, y, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(9 * density);
        paint.setColor(0x55FFFFFF);
        c.drawCircle(x, y, r, paint);
        paint.setColor(colour);
        paint.setShadowLayer((5 + 8 * breathe) * density, 0, 0, colour);
        c.drawArc(ring, -90, 360 * level / 100f, false, paint);
        paint.clearShadowLayer();
        if (moving && level > 3) {
            // A bead of light running along the filled part.
            float at = (now % 1800) / 1800f * 360 * level / 100f;
            paint.setColor(0xFFFFFFFF);
            c.drawArc(ring, -90 + at, 8, false, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(r * .5f);
        paint.setShadowLayer(4 * density, 0, density, 0x66000000);
        c.drawText(level + "%", x, y + r * .08f, paint);
        paint.setTextSize(r * .2f);
        c.drawText("\u26A1 Charging", x, y + r * .45f, paint);
        paint.clearShadowLayer();
        if (moving) postInvalidateDelayed(32);
    }
}
