package com.liquid.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import java.util.Calendar;

/** The liquid touches: ripples, droplet folders, soft edges, changing light and breathing glass. */
class LiquidFx {
    /** A ring of water spreading out from whatever is being held. */
    static void ripple(final ViewGroup root, View held) {
        int[] at = new int[2], base = new int[2];
        held.getLocationInWindow(at);
        root.getLocationInWindow(base);
        final float x = at[0] - base[0] + held.getWidth() / 2f, y = at[1] - base[1] + held.getHeight() / 2f;
        final float reach = Math.max(held.getWidth(), held.getHeight()) * 1.6f;
        final float line = held.getResources().getDisplayMetrics().density;
        final long began = SystemClock.uptimeMillis();
        root.addView(new View(root.getContext()) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override protected void onDraw(Canvas c) {
                float t = (SystemClock.uptimeMillis() - began) / 650f;
                if (t >= 1) {
                    final View me = this;
                    post(() -> root.removeView(me));
                    return;
                }
                paint.setStyle(Paint.Style.STROKE);
                for (int ring = 0; ring < 3; ring++) {
                    float p = t - ring * .16f;
                    if (p <= 0) continue;
                    paint.setStrokeWidth((5 - ring) * line * (1 - p));
                    paint.setColor(0xFFFFFFFF);
                    paint.setAlpha((int) (170 * (1 - p)));
                    c.drawCircle(x, y, reach * p, paint);
                }
                postInvalidateOnAnimation();
            }
        });
    }

    /** Opens a panel like a droplet growing out of the folder that was tapped. */
    static void droplet(final View panel, final View from) {
        panel.animate().cancel();
        panel.setTranslationY(0);
        panel.setAlpha(0);
        panel.post(() -> {
            int[] a = new int[2], b = new int[2];
            from.getLocationInWindow(a);
            panel.getLocationInWindow(b);
            panel.setPivotX(a[0] - b[0] + from.getWidth() / 2f);
            panel.setPivotY(a[1] - b[1] + from.getHeight() / 2f);
            panel.setScaleX(.12f);
            panel.setScaleY(.12f);
            panel.animate().alpha(1).scaleX(1).scaleY(1).setDuration(380)
                    .setInterpolator(new OvershootInterpolator(.9f)).start();
        });
    }

    /** An icon gives way like liquid when something is dragged over it. */
    static void press(View v, boolean over) {
        v.animate().scaleX(over ? 1.18f : 1).scaleY(over ? .86f : 1).setDuration(over ? 160 : 380)
                .setInterpolator(over ? new DecelerateInterpolator() : new OvershootInterpolator(4f))
                .start();
    }

    /** A tint that follows the time of day, with a slow glow that swells and fades. */
    static class Light extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean day, breathe;
        private Shader sky, glow;
        private int hour = -1;

        Light(Context c, boolean day, boolean breathe) {
            super(c);
            this.day = day;
            this.breathe = breathe;
        }

        private static int colourAt(int hour) {
            if (hour >= 5 && hour < 10) return 0x2A8FD8FF;   // cool, clear morning
            if (hour >= 10 && hour < 16) return 0x10FFFFFF;  // bright midday
            if (hour >= 16 && hour < 19) return 0x2EFFAA55;  // warm evening
            return 0x38804020;                               // dense, warm night
        }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            hour = -1;
            glow = new RadialGradient(0, 0, Math.max(1, w), 0x30FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (day) {
                int now = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                if (now != hour) {
                    hour = now;
                    int colour = colourAt(now);
                    sky = new LinearGradient(0, 0, 0, h, colour, colour & 0x00FFFFFF, Shader.TileMode.CLAMP);
                }
                paint.setShader(sky);
                paint.setAlpha(255);
                c.drawRect(0, 0, w, h, paint);
            }
            if (breathe && glow != null) {
                // One breath every seven seconds.
                float breath = (float) (.5 - .5 * Math.cos(SystemClock.uptimeMillis() % 7000 / 7000.0 * Math.PI * 2));
                c.save();
                c.translate(w / 2, h * .72f);
                c.scale(1 + breath * .18f, 1 + breath * .18f);
                paint.setShader(glow);
                paint.setAlpha((int) (60 + 195 * breath));
                c.drawCircle(0, 0, w, paint);
                c.restore();
                // A gentle pace, to go easy on the battery.
                postInvalidateDelayed(66);
            }
        }
    }
}
