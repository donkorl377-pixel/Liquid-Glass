package com.liquid.launcher;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.LinearLayout;
import java.io.File;

public class RecorderActivity extends Base {
    private static final int CAPTURE = 9;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state == null && getIntent().getBooleanExtra("start", false)) start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private boolean mic() {
        return prefs().getBoolean("mic", false) && (Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED);
    }

    private void render() {
        LinearLayout list = screen("Screen Recorder");
        if (RecordService.running) {
            row(list, "\u25A0  Stop recording", v -> {
                startService(new Intent(this, RecordService.class).setAction("stop"));
                v.postDelayed(this::render, 800);
            });
        } else row(list, "\u25CF  Start recording", v -> start());
        row(list, "Microphone:  " + (mic() ? "On" : "Off"), v -> {
            boolean on = !mic();
            prefs().edit().putBoolean("mic", on).apply();
            if (on && Build.VERSION.SDK_INT >= 23 && !mic()) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 3);
            }
            render();
        });
        recordings(list);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        render();
    }

    private void start() {
        MediaProjectionManager manager =
                (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(manager.createScreenCaptureIntent(), CAPTURE);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != CAPTURE || result != RESULT_OK) return;
        Intent i = new Intent(this, RecordService.class)
                .putExtra("code", result).putExtra("data", data).putExtra("mic", mic());
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
        toast("Recording. Tap the notification to stop.");
        finish();
    }

    private void recordings(LinearLayout list) {
        list.addView(label("Recordings", 18));
        if (Build.VERSION.SDK_INT < 29) {
            File folder = getExternalFilesDir(null);
            File[] files = folder == null ? null : folder.listFiles();
            if (files != null) {
                for (File f : files) row(list, f.getName() + "\n" + folder, v -> {});
            }
            return;
        }
        Uri all = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        try (Cursor c = getContentResolver().query(all,
                new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME},
                MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?", new String[]{"Movies/LiquidLauncher%"},
                MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            while (c != null && c.moveToNext()) {
                Uri one = ContentUris.withAppendedId(all, c.getLong(0));
                row(list, "\u25B6  " + c.getString(1), v -> safeStart(new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(one, "video/mp4")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)));
            }
        } catch (Exception e) {
            list.addView(label("Couldn't list recordings", 14));
        }
    }
}
