package com.liquid.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/** The record button: no screen of its own, just Android's permission question and then recording. */
public class RecordNowActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (RecordService.running) {
            startService(new Intent(this, RecordService.class).setAction("stop"));
            Toast.makeText(this, "Recording saved", Toast.LENGTH_SHORT).show();
            finish();
        } else if (state == null) {
            MediaProjectionManager manager =
                    (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(manager.createScreenCaptureIntent(), 1);
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result == RESULT_OK && data != null) {
            SharedPreferences p = getSharedPreferences("launcher", Context.MODE_PRIVATE);
            boolean mic = p.getBoolean("mic", false) && (Build.VERSION.SDK_INT < 23
                    || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED);
            Intent i = new Intent(this, RecordService.class)
                    .putExtra("code", result).putExtra("data", data).putExtra("mic", mic);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            Toast.makeText(this, "Recording. Tap Record again to stop.", Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
