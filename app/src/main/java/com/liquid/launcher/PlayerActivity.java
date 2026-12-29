package com.liquid.launcher;

import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.MediaController;
import android.widget.VideoView;

/** Plays any video or audio file the phone can decode. */
public class PlayerActivity extends Base {
    private VideoView video;
    private int at;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Uri file = getIntent().getData();
        if (file == null) {
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (MusicService.live != null) MusicService.live.pause();
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        root.setFitsSystemWindows(true);
        video = new VideoView(this);
        root.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        setContentView(root);
        MediaController controls = new MediaController(this);
        controls.setAnchorView(video);
        video.setMediaController(controls);
        video.setOnPreparedListener(p -> controls.show(3000));
        video.setOnErrorListener((p, what, extra) -> {
            toast("This phone can't play that file");
            finish();
            return true;
        });
        video.setVideoURI(file);
        video.start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (video != null) {
            at = video.getCurrentPosition();
            video.pause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (video != null && at > 0) {
            video.seekTo(at);
            video.start();
        }
    }
}
