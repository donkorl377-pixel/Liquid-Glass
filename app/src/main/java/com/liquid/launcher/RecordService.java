package com.liquid.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.widget.Toast;
import java.io.File;

/** Records the screen (and the microphone if asked) to an MP4 until stopped. */
public class RecordService extends Service {
    static boolean running;
    private MediaProjection projection;
    private VirtualDisplay display;
    private MediaRecorder recorder;
    private ParcelFileDescriptor file;
    private Uri saved;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    @SuppressWarnings("deprecation")
    public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || "stop".equals(intent.getAction())) {
            finish();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        boolean mic = intent.getBooleanExtra("mic", false);
        try {
            foreground(mic);
            MediaProjectionManager manager =
                    (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            projection = manager.getMediaProjection(intent.getIntExtra("code", 0),
                    (Intent) intent.getParcelableExtra("data"));
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { finish(); }
            }, null);

            DisplayMetrics m = new DisplayMetrics();
            ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
            int width = 720;
            int height = Math.round(width * (float) m.heightPixels / m.widthPixels / 16) * 16;

            recorder = new MediaRecorder();
            if (mic) recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            if (mic) recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setVideoSize(width, height);
            recorder.setVideoFrameRate(30);
            recorder.setVideoEncodingBitRate(6000000);
            String name = "Screen_" + System.currentTimeMillis() + ".mp4";
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/LiquidLauncher");
                saved = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
                file = getContentResolver().openFileDescriptor(saved, "w");
                recorder.setOutputFile(file.getFileDescriptor());
            } else {
                recorder.setOutputFile(new File(getExternalFilesDir(null), name).getPath());
            }
            recorder.prepare();
            display = projection.createVirtualDisplay("record", width, height, m.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder.getSurface(), null, null);
            recorder.start();
            running = true;
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't start recording", Toast.LENGTH_LONG).show();
            finish();
        }
        return START_NOT_STICKY;
    }

    @SuppressWarnings("deprecation")
    private void foreground(boolean mic) {
        Notification.Builder n;
        if (Build.VERSION.SDK_INT >= 26) {
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(
                    new NotificationChannel("record", "Screen recording", NotificationManager.IMPORTANCE_LOW));
            n = new Notification.Builder(this, "record");
        } else n = new Notification.Builder(this);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, RecordService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        Notification note = n.setSmallIcon(android.R.drawable.presence_video_online)
                .setContentTitle("Recording your screen")
                .setContentText("Tap to stop")
                .setContentIntent(stop)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 29) {
            int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
            if (mic && Build.VERSION.SDK_INT >= 30) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            startForeground(2, note, type);
        } else startForeground(2, note);
    }

    private void finish() {
        boolean was = running;
        running = false;
        if (recorder != null) {
            try { if (was) recorder.stop(); }
            catch (RuntimeException e) { was = false; }
            recorder.release();
            recorder = null;
        }
        if (display != null) display.release();
        display = null;
        MediaProjection p = projection;
        projection = null;
        if (p != null) p.stop();
        try { if (file != null) file.close(); } catch (Exception ignored) {}
        file = null;
        if (saved != null) {
            // A recording that failed leaves no broken file behind.
            if (!was) getContentResolver().delete(saved, null, null);
            saved = null;
        }
        if (was) Toast.makeText(this, "Recording saved", Toast.LENGTH_SHORT).show();
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (running) finish();
        super.onDestroy();
    }
}
