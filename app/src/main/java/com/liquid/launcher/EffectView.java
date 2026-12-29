package com.liquid.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;
import java.util.Random;

/** Snow, bubbles, rain, leaves or fireworks over the wallpaper. It ignores touches. */
public class EffectView extends View {
    static final int SNOW = 1, BUBBLES = 2, RAIN = 3, LEAVES = 4, FIREWORKS = 5, AURORA = 7;
    private static final int COUNT = 45;
    private static final int[] LEAF = {0xDDE8842C, 0xDDD9531E, 0xDDB5A11F, 0xDD8C5A2B};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] bits = new float[COUNT][3]; // across, down, size
    private final int kind;

    public EffectView(Context c, int kind) {
        super(c);
        this.kind = kind;
        Random random = new Random();
        for (float[] b : bits) {
            b[0] = random.nextFloat();
            b[1] = random.nextFloat();
            b[2] = 1 + random.nextFloat() * 2.5f;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        float seconds = (SystemClock.uptimeMillis() % 3600000L) / 1000f;
        if (kind == FIREWORKS) fireworks(canvas, seconds, d);
        else if (kind == AURORA) aurora(canvas, seconds);
        else for (int i = 0; i < COUNT; i++) {
            float[] b = bits[i];
            float speed = kind == RAIN ? .25f : kind == BUBBLES ? .018f : .025f;
            float moved = (b[1] + seconds * b[2] * speed) % 1f;
            float sway = kind == RAIN ? 0 : (float) Math.sin(seconds + i) * 8 * d;
            float x = b[0] * getWidth() + sway;
            float y = (kind == BUBBLES ? 1 - moved : moved) * getHeight();
            paint.setStyle(Paint.Style.FILL);
            if (kind == SNOW) {
                paint.setColor(0xCCFFFFFF);
                canvas.drawCircle(x, y, b[2] * d, paint);
            } else if (kind == BUBBLES) {
                paint.setColor(0x99FFFFFF);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(d);
                canvas.drawCircle(x, y, b[2] * 3 * d, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(x - b[2] * d, y - b[2] * d, b[2] * .6f * d, paint);
            } else if (kind == RAIN) {
                paint.setColor(0x88CFE8FF);
                paint.setStrokeWidth(b[2] * .5f * d);
                canvas.drawLine(x, y, x, y + b[2] * 7 * d, paint);
            } else if (i % 2 == 0) {
                // Fewer leaves than flakes, each turning as it falls.
                paint.setColor(LEAF[i / 2 % LEAF.length]);
                canvas.save();
                canvas.rotate((seconds * 40 + i * 37) % 360, x, y);
                canvas.drawOval(x - b[2] * 3 * d, y - b[2] * 1.5f * d,
                        x + b[2] * 3 * d, y + b[2] * 1.5f * d, paint);
                canvas.restore();
            }
        }
        postInvalidateDelayed(40);
    }

    // Three soft ribbons of light drifting across the top of the screen.
    private void aurora(Canvas canvas, float seconds) {
        float w = getWidth(), h = getHeight();
        int[] colours = {0x34D399, 0x22D3EE, 0x8B5CF6};
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 3; i++) {
            float base = h * (.14f + i * .09f);
            float a = (float) Math.sin(seconds * .35f + i * 2) * h * .07f;
            float b = (float) Math.cos(seconds * .28f + i) * h * .07f;
            Path ribbon = new Path();
            ribbon.moveTo(-w * .1f, base);
            ribbon.cubicTo(w * .3f, base + a, w * .65f, base - b, w * 1.1f, base + a / 2);
            // Wide and faint underneath, narrower and brighter on top.
            for (int layer = 0; layer < 4; layer++) {
                paint.setStrokeWidth(h * (.13f - layer * .03f));
                paint.setColor(0x14000000 | colours[i]);
                canvas.drawPath(ribbon, paint);
            }
        }
    }

    // Three bursts at a time, each opening, falling a little and fading.
    private void fireworks(Canvas canvas, float seconds, float d) {
        paint.setStyle(Paint.Style.FILL);
        float[] hsv = {0, .7f, 1};
        for (int burst = 0; burst < 3; burst++) {
            float time = seconds / 2.2f + burst / 3f;
            int round = (int) time;
            float age = time - round;
            Random random = new Random(round * 31L + burst);
            float cx = (.15f + random.nextFloat() * .7f) * getWidth();
            float cy = (.08f + random.nextFloat() * .45f) * getHeight();
            hsv[0] = random.nextFloat() * 360;
            paint.setColor(Color.HSVToColor((int) (255 * (1 - age)), hsv));
            float reach = (1 - (1 - age) * (1 - age)) * 90 * d;
            for (int spark = 0; spark < 28; spark++) {
                double angle = spark * Math.PI * 2 / 28;
                float far = spark % 2 == 0 ? reach : reach * .6f;
                canvas.drawCircle(cx + (float) Math.cos(angle) * far,
                        cy + (float) Math.sin(angle) * far + age * age * 40 * d, 2.2f * d, paint);
            }
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) invalidate();
    }
}
