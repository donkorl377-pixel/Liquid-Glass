package com.liquid.launcher;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.FrameLayout;

/** The control centre shown on top of whatever app is open. */
public class ControlActivity extends Base {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x66000000);
        root.setOnClickListener(v -> finish());
        // Not shown itself; it gives the glass its blurred picture.
        Wallpaper wallpaper = new Wallpaper(this);
        wallpaper.dark = dark();
        wallpaper.glow = accent();
        wallpaper.style = prefs().getInt("glassStyle", 0);
        wallpaper.setAlpha(0);
        root.addView(wallpaper);
        FrameLayout.LayoutParams low = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        low.setMargins(dp(10), 0, dp(10), dp(30));
        root.addView(ControlPanel.build(this, wallpaper, this::finish), low);
        setContentView(root);
    }

    @Override
    protected void onStop() {
        super.onStop();
        finish();
    }
}
