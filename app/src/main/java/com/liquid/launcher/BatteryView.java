package com.liquid.launcher;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** Liquid that fills the card as far as the battery is charged. */
public class BatteryView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path water = new Path(), corners = new Path();
    private final boolean still;
    private int level;
    private boolean charging;

    public BatteryView(Context c, boolean still) {
        super(c);
        this.still = still;
    }

    void set(int level, boolean charging) {
        this.level = level;
        this.charging = charging;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight();
        corners.reset();
        corners.addRoundRect(new RectF(0, 0, w, h), 22 * d, 22 * d, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(corners);
        float top = h * (1 - level / 100f);
        float phase = still ? 0 : (SystemClock.uptimeMillis() % 2000L) / 2000f * (float) Math.PI * 2;
        water.reset();
        water.moveTo(0, h);
        for (float x = 0; x <= w + 8 * d; x += 8 * d) {
            water.lineTo(x, top + (float) Math.sin(x / (24 * d) + phase) * (charging ? 4 : 2) * d);
        }
        water.lineTo(w + 8 * d, h);
        water.close();
        paint.setColor(level <= 15 && !charging ? 0xAAFF453A : charging ? 0xAA30D158 : 0xAA0A84FF);
        canvas.drawPath(water, paint);
        canvas.restore();
        paint.setColor(Color.WHITE);
        paint.setTextSize(20 * d);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setShadowLayer(6, 0, 1, 0xB0000000);
        canvas.drawText((charging ? "\u26A1 " : "") + level + "%", w / 2, h / 2 + 7 * d, paint);
        paint.clearShadowLayer();
        if (charging && !still) postInvalidateDelayed(50);
    }
}
