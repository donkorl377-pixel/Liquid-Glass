package com.liquid.launcher;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;
import java.io.File;

/** A looping video behind the home screen. It only plays while the launcher is showing. */
class VideoBackground extends TextureView implements TextureView.SurfaceTextureListener {
    private MediaPlayer player;
    private boolean ready, wanted = true;

    static File file(Context c) { return new File(c.getFilesDir(), "live.mp4"); }

    VideoBackground(Context c) {
        super(c);
        setSurfaceTextureListener(this);
    }

    void play() {
        wanted = true;
        if (player == null || !ready) return;
        // Stay silent if music is already playing.
        AudioManager audio = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        boolean sound = getContext().getSharedPreferences("launcher", Context.MODE_PRIVATE)
                .getBoolean("videoSound", true);
        if (!player.isPlaying()) {
            float volume = sound && !audio.isMusicActive() ? 1 : 0;
            player.setVolume(volume, volume);
            player.start();
        }
    }

    void pause() {
        wanted = false;
        if (player != null && ready && player.isPlaying()) player.pause();
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture texture, int w, int h) {
        try {
            player = new MediaPlayer();
            player.setSurface(new Surface(texture));
            player.setDataSource(file(getContext()).getPath());
            player.setLooping(true);
            player.setOnVideoSizeChangedListener((p, vw, vh) -> crop(vw, vh));
            player.setOnPreparedListener(p -> {
                ready = true;
                if (wanted) play();
            });
            player.prepareAsync();
        } catch (Exception e) {
            release();
        }
    }

    // Fill the screen without stretching the picture.
    private void crop(int videoWidth, int videoHeight) {
        float w = getWidth(), h = getHeight();
        if (w == 0 || h == 0 || videoWidth == 0 || videoHeight == 0) return;
        float scale = Math.max(w / videoWidth, h / videoHeight);
        Matrix m = new Matrix();
        m.setScale(videoWidth * scale / w, videoHeight * scale / h, w / 2, h / 2);
        setTransform(m);
    }

    private void release() {
        if (player != null) player.release();
        player = null;
        ready = false;
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        release();
        return true;
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int w, int h) {}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {}
}
