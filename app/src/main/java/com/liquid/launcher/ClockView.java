package com.liquid.launcher;

import android.content.Context;
import android.graphics.*;
import android.text.format.DateFormat;
import android.view.View;
import java.util.Calendar;
import java.util.Locale;

/** Drawn clock designs: big stacked digits, a glass analog dial, or a glowing ring. */
class ClockView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int style, accent;
    private final float density;

    ClockView(Context c, int style, int accent) {
        super(c);
        this.style = style;
        this.accent = accent;
        density = getResources().getDisplayMetrics().density;
    }

    private void text(Canvas c, String words, float x, float y, float size, int colour, String font) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colour);
        paint.setTextSize(size);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create(font, Typeface.NORMAL));
        paint.setShadowLayer(6 * density, 0, 2 * density, 0x88000000);
        c.drawText(words, x, y, paint);
        paint.clearShadowLayer();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), mid = w / 2;
        Calendar now = Calendar.getInstance();
        boolean twentyFour = DateFormat.is24HourFormat(getContext());
        int hour = now.get(twentyFour ? Calendar.HOUR_OF_DAY : Calendar.HOUR);
        if (!twentyFour && hour == 0) hour = 12;
        int minute = now.get(Calendar.MINUTE), second = now.get(Calendar.SECOND);
        String date = DateFormat.format("EEE d MMM", now).toString();

        if (style == 5) {
            // Two split cards, like a flip clock.
            float gap = 10 * density, wide = Math.min((w - gap * 3) / 2, h * .8f), tall = h * .76f;
            String[] digits = {String.format(Locale.getDefault(), "%02d", hour),
                    String.format(Locale.getDefault(), "%02d", minute)};
            for (int i = 0; i < 2; i++) {
                float left = i == 0 ? mid - gap / 2 - wide : mid + gap / 2;
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xCC15151C);
                c.drawRoundRect(new RectF(left, 0, left + wide, tall), 18 * density, 18 * density, paint);
                text(c, digits[i], left + wide / 2, tall / 2 + wide * .22f, wide * .62f,
                        0xFFFFFFFF, "sans-serif-condensed");
                paint.setColor(0xFF000000);
                c.drawRect(left, tall / 2 - density, left + wide, tall / 2 + density, paint);
            }
            text(c, date, mid, h * .95f, 15 * density, 0xFFFFFFFF, "sans-serif-medium");
        } else if (style == 6) {
            int twelve = now.get(Calendar.HOUR);
            String minutes = minute == 0 ? "o'clock" : minute < 10 ? "oh " + words(minute) : words(minute);
            text(c, "it is", mid, h * .16f, 18 * density, 0xFFDDDDDD, "sans-serif-light");
            text(c, words(twelve == 0 ? 12 : twelve), mid, h * .46f, h * .27f, 0xFFFFFFFF, "sans-serif-black");
            text(c, minutes, mid, h * .72f, h * .19f, accent, "sans-serif-medium");
            text(c, date, mid, h * .93f, 14 * density, 0xFFFFFFFF, "sans-serif-medium");
        } else if (style == 2) {
            // Hours over minutes, the minutes in the accent colour.
            float size = h * .46f;
            text(c, String.format(Locale.getDefault(), "%02d", hour), mid, h * .41f, size,
                    0xFFFFFFFF, "sans-serif-black");
            text(c, String.format(Locale.getDefault(), "%02d", minute), mid, h * .8f, size,
                    accent, "sans-serif-black");
            text(c, date, mid, h * .97f, 14 * density, 0xFFFFFFFF, "sans-serif-medium");
        } else {
            float r = h / 2 - 8 * density;
            RectF ring = new RectF(mid - r, h / 2 - r, mid + r, h / 2 + r);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x55101018);
            c.drawCircle(mid, h / 2, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(2 * density);
            paint.setShader(new LinearGradient(ring.left, ring.top, ring.right, ring.bottom,
                    new int[]{0xEEFFFFFF, 0x22FFFFFF, 0x99FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawCircle(mid, h / 2, r, paint);
            paint.setShader(null);
            if (style == 3) {
                for (int i = 0; i < 12; i++) {
                    hand(c, i * 30, r * (i % 3 == 0 ? .74f : .84f), r * .9f, 2, 0xCCFFFFFF);
                }
                hand(c, hour % 12 * 30 + minute / 2f, 0, r * .48f, 6, 0xFFFFFFFF);
                hand(c, minute * 6, 0, r * .72f, 4, 0xFFFFFFFF);
                hand(c, second * 6, -r * .12f, r * .8f, 1.5f, accent);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(accent);
                c.drawCircle(mid, h / 2, 5 * density, paint);
            } else {
                // The glowing arc fills as the minute passes through the hour.
                paint.setStrokeWidth(7 * density);
                paint.setColor(accent);
                paint.setShadowLayer(9 * density, 0, 0, accent);
                ring.inset(6 * density, 6 * density);
                c.drawArc(ring, -90, (minute * 60 + second) / 10f, false, paint);
                paint.clearShadowLayer();
                text(c, String.format(Locale.getDefault(), "%d:%02d", hour, minute), mid, h / 2 + r * .12f,
                        r * .5f, 0xFFFFFFFF, "sans-serif-light");
                text(c, date, mid, h / 2 + r * .45f, r * .17f, 0xFFDDDDDD, "sans-serif-medium");
            }
        }
        postInvalidateDelayed(1000 - System.currentTimeMillis() % 1000);
    }

    private static String words(int n) {
        String[] small = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
                "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen",
                "eighteen", "nineteen"};
        if (n < 20) return small[n];
        String[] tens = {"twenty", "thirty", "forty", "fifty"};
        return tens[n / 10 - 2] + (n % 10 == 0 ? "" : " " + small[n % 10]);
    }

    private void hand(Canvas c, float degrees, float from, float to, float width, int colour) {
        double a = Math.toRadians(degrees - 90);
        float x = getWidth() / 2f, y = getHeight() / 2f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width * density);
        paint.setColor(colour);
        c.drawLine(x + (float) Math.cos(a) * from, y + (float) Math.sin(a) * from,
                x + (float) Math.cos(a) * to, y + (float) Math.sin(a) * to, paint);
    }
}
