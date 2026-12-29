package com.liquid.launcher;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/** Notices a long press on a widget while still letting ordinary taps reach it. */
class HoldFrame extends FrameLayout {
    private final Runnable onHold;
    private boolean held;
    private float downX, downY;
    private final Runnable fire = () -> {
        held = true;
        onHold();
    };

    HoldFrame(Context c, Runnable onHold) {
        super(c);
        this.onHold = onHold;
    }

    private void onHold() { onHold.run(); }

    private void watch(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            held = false;
            downX = e.getRawX();
            downY = e.getRawY();
            removeCallbacks(fire);
            postDelayed(fire, ViewConfiguration.getLongPressTimeout());
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || Math.hypot(e.getRawX() - downX, e.getRawY() - downY)
                > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
            removeCallbacks(fire);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        watch(e);
        return held;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        // The first touch was already seen above.
        if (e.getActionMasked() != MotionEvent.ACTION_DOWN) watch(e);
        return true;
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(fire);
        super.onDetachedFromWindow();
    }
}
