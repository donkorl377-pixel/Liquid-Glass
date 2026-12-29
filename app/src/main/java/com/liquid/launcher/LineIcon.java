package com.liquid.launcher;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Small flat symbols for the lock screen, drawn so no phone turns them into emoji. */
class LineIcon extends View {
    static final int LOCK = 0, TORCH = 1, CAMERA = 2, NOTE = 3, SUN = 4, PLAY = 5, NEXT = 6;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int kind, colour;

    LineIcon(Context c, int kind, int colour) {
        super(c);
        this.kind = kind;
        this.colour = colour;
    }

    @Override
    protected void onDraw(Canvas c) {
        float side = Math.min(getWidth(), getHeight()) * (kind == LOCK || kind == SUN ? .9f : .5f);
        c.translate((getWidth() - side) / 2, (getHeight() - side) / 2);
        float u = side / 24;
        c.scale(u, u);
        paint.setColor(colour);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeWidth(2.4f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        Path p = new Path();
        if (kind == LOCK) {
            c.drawRoundRect(new RectF(4, 10, 20, 22), 3, 3, paint);
            paint.setStyle(Paint.Style.STROKE);
            c.drawArc(new RectF(7, 2, 17, 14), 180, 180, false, paint);
            c.drawLine(7, 8, 7, 10, paint);
            c.drawLine(17, 8, 17, 10, paint);
        } else if (kind == TORCH) {
            c.drawRect(6, 1, 18, 4, paint);
            p.moveTo(6, 6);
            p.lineTo(18, 6);
            p.lineTo(15, 11);
            p.lineTo(15, 23);
            p.lineTo(9, 23);
            p.lineTo(9, 11);
            p.close();
            c.drawPath(p, paint);
        } else if (kind == CAMERA) {
            p.setFillType(Path.FillType.EVEN_ODD);
            p.addRoundRect(new RectF(1, 6, 23, 21), 3, 3, Path.Direction.CW);
            p.addCircle(12, 13.5f, 4.5f, Path.Direction.CW);
            c.drawPath(p, paint);
            c.drawRoundRect(new RectF(8, 3, 16, 8), 1.5f, 1.5f, paint);
        } else if (kind == NOTE) {
            c.drawOval(new RectF(3, 16, 10, 22), paint);
            c.drawOval(new RectF(14, 14, 21, 20), paint);
            paint.setStyle(Paint.Style.STROKE);
            c.drawLine(9, 19, 9, 5, paint);
            c.drawLine(20, 17, 20, 3, paint);
            c.drawLine(9, 5, 20, 3, paint);
        } else if (kind == SUN) {
            c.drawArc(new RectF(7, 10, 17, 20), 180, 180, true, paint);
            paint.setStyle(Paint.Style.STROKE);
            c.drawLine(2, 19, 22, 19, paint);
            c.drawLine(12, 3, 12, 6, paint);
            c.drawLine(4, 8, 6, 10, paint);
            c.drawLine(20, 8, 18, 10, paint);
        } else if (kind == PLAY) {
            // Play and pause share one button.
            p.moveTo(1, 4);
            p.lineTo(13, 12);
            p.lineTo(1, 20);
            p.close();
            c.drawPath(p, paint);
            c.drawRect(15, 4, 18, 20, paint);
            c.drawRect(21, 4, 24, 20, paint);
        } else {
            p.moveTo(3, 4);
            p.lineTo(17, 12);
            p.lineTo(3, 20);
            p.close();
            c.drawPath(p, paint);
            c.drawRect(18, 4, 22, 20, paint);
        }
    }
}
