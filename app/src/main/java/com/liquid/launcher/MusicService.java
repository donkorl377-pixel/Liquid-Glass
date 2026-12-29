package com.liquid.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Keeps music playing in the background, with the equalizer applied. */
public class MusicService extends Service {
    static class Song {
        long id;
        String title, artist;
        Uri uri() { return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id); }
    }

    static final List<Song> songs = new ArrayList<>();
    static int current = -1;
    static boolean shuffle, repeat;
    static MusicService live;
    static Runnable changed;

    Equalizer equalizer;
    BassBoost bass;
    private MediaPlayer player;
    private boolean ready;
    private int failures;
    int sleepChoice;
    private final android.os.Handler timer = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable goToSleep = () -> {
        sleepChoice = 0;
        pause();
    };

    private final AudioManager.OnAudioFocusChangeListener focus = change -> {
        if (change < 0) pause();
    };
    // Pause when headphones are pulled out.
    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { pause(); }
    };

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        live = this;
        player = new MediaPlayer();
        player.setAudioStreamType(AudioManager.STREAM_MUSIC);
        player.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
        player.setOnPreparedListener(p -> {
            ready = true;
            failures = 0;
            resume();
        });
        player.setOnCompletionListener(p -> {
            if (repeat) play(current);
            else skip(1);
        });
        player.setOnErrorListener((p, what, extra) -> {
            ready = false;
            // Skip a broken file, but don't loop forever if they all fail.
            if (++failures < 5) skip(1);
            return true;
        });
        registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        try {
            equalizer = new Equalizer(0, player.getAudioSessionId());
            equalizer.setEnabled(true);
            bass = new BassBoost(0, player.getAudioSessionId());
            bass.setEnabled(true);
        } catch (Exception e) {
            // Some phones have no effects engine; music still plays.
        }
        applySound();
    }

    void sleep(int choice) {
        sleepChoice = choice;
        timer.removeCallbacks(goToSleep);
        int[] minutes = {0, 15, 30, 60};
        if (choice > 0) timer.postDelayed(goToSleep, minutes[choice] * 60000L);
    }

    // Changing the speed of a paused player would start it, so only do it while playing.
    void applySpeed() {
        if (Build.VERSION.SDK_INT < 23 || !isPlaying()) return;
        float[] speeds = {1f, 1.25f, 1.5f, .75f};
        int choice = getSharedPreferences("launcher", MODE_PRIVATE).getInt("musicSpeed", 0);
        try { player.setPlaybackParams(player.getPlaybackParams().setSpeed(speeds[choice])); }
        catch (Exception ignored) {}
    }

    void applySound() {
        SharedPreferences p = getSharedPreferences("launcher", MODE_PRIVATE);
        try {
            if (equalizer != null) {
                for (short b = 0; b < equalizer.getNumberOfBands(); b++) {
                    equalizer.setBandLevel(b, (short) p.getInt("eq" + b, 0));
                }
            }
            if (bass != null) bass.setStrength((short) p.getInt("bass", 0));
        } catch (Exception ignored) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        showNotification();
        String action = intent == null ? null : intent.getAction();
        if ("play".equals(action)) play(intent.getIntExtra("index", 0));
        else if ("toggle".equals(action)) toggle();
        else if ("next".equals(action)) skip(1);
        else if ("prev".equals(action)) skip(-1);
        else if ("stop".equals(action) || songs.isEmpty()) {
            stopForeground(true);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    void play(int index) {
        if (index < 0 || index >= songs.size()) return;
        current = index;
        ready = false;
        try {
            player.reset();
            player.setDataSource(this, songs.get(index).uri());
            player.prepareAsync();
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't play that song", Toast.LENGTH_SHORT).show();
        }
        update();
    }

    void skip(int by) {
        if (songs.isEmpty()) return;
        int next = shuffle ? new Random().nextInt(songs.size())
                : (current + by + songs.size()) % songs.size();
        play(next);
    }

    @SuppressWarnings("deprecation")
    private void resume() {
        AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        audio.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        player.start();
        applySpeed();
        update();
    }

    void pause() {
        if (isPlaying()) player.pause();
        update();
    }

    void toggle() {
        if (isPlaying()) pause();
        else if (ready) resume();
        else play(Math.max(0, current));
    }

    boolean isPlaying() { return ready && player.isPlaying(); }
    int position() { return ready ? player.getCurrentPosition() : 0; }
    int duration() { return ready ? player.getDuration() : 0; }
    void seek(int to) { if (ready) player.seekTo(to); }

    private void update() {
        showNotification();
        if (changed != null) changed.run();
    }

    private PendingIntent command(String action, int code) {
        return PendingIntent.getService(this, code,
                new Intent(this, MusicService.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
    }

    @SuppressWarnings("deprecation")
    private void showNotification() {
        Notification.Builder n;
        if (Build.VERSION.SDK_INT >= 26) {
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(
                    new NotificationChannel("music", "Music", NotificationManager.IMPORTANCE_LOW));
            n = new Notification.Builder(this, "music");
        } else n = new Notification.Builder(this);
        Song s = current >= 0 && current < songs.size() ? songs.get(current) : null;
        n.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(s == null ? "Liquid Music" : s.title)
                .setContentText(s == null ? "" : s.artist)
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MusicActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .addAction(android.R.drawable.ic_media_previous, "Previous", command("prev", 1))
                .addAction(isPlaying() ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                        "Play or pause", command("toggle", 2))
                .addAction(android.R.drawable.ic_media_next, "Next", command("next", 3))
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", command("stop", 4))
                .setStyle(new Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2));
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(3, n.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else startForeground(3, n.build());
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onDestroy() {
        unregisterReceiver(noisy);
        timer.removeCallbacks(goToSleep);
        ((AudioManager) getSystemService(AUDIO_SERVICE)).abandonAudioFocus(focus);
        if (equalizer != null) equalizer.release();
        if (bass != null) bass.release();
        player.release();
        ready = false;
        live = null;
        if (changed != null) changed.run();
        super.onDestroy();
    }
}
