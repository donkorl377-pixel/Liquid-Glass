package com.liquid.launcher;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

/** Horizontal home pages that snap, plus swipe down for search. */
public class Pager extends HorizontalScrollView {
    interface Listener {
        void onPage(int page);
        void onScroll();
        void onSwipeDown();
        void onSwipeUp();
        void onResize();
    }

    final LinearLayout strip;
    Listener listener;
    boolean gestures = true;
    boolean iconSwiped;
    private int page, startPage;
    private float downX, downY;

    public Pager(Context c) {
        super(c);
        strip = new LinearLayout(c);
        addView(strip, new LayoutParams(-2, -1));
        setFillViewport(true);
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
    }

    int page() { return page; }

    void goTo(int p, boolean smooth) {
        page = Math.max(0, Math.min(p, strip.getChildCount() - 1));
        if (smooth) smoothScrollTo(page * getWidth(), 0);
        else scrollTo(page * getWidth(), 0);
        if (listener != null) listener.onPage(page);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            startPage = page;
        }
        super.dispatchTouchEvent(e);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            float dx = e.getX() - downX, dy = e.getY() - downY;
            float density = getResources().getDisplayMetrics().density;
            int target = startPage;
            if (Math.abs(dx) > getWidth() * 0.15f && Math.abs(dx) > Math.abs(dy)) {
                target += dx < 0 ? 1 : -1;
            } else if (gestures && !iconSwiped && listener != null && action == MotionEvent.ACTION_UP
                    && Math.abs(dy) > 70 * density && Math.abs(dy) > Math.abs(dx) * 1.5f) {
                if (dy > 0) listener.onSwipeDown();
                else listener.onSwipeUp();
            }
            goTo(target, true);
            iconSwiped = false;
        }
        return true;
    }

    // Snapping replaces free flinging.
    @Override public void fling(int velocity) {}

    @Override
    protected void onScrollChanged(int x, int y, int oldX, int oldY) {
        super.onScrollChanged(x, y, oldX, oldY);
        if (listener != null) listener.onScroll();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        post(() -> { if (listener != null) listener.onResize(); });
    }
}
