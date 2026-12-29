package com.liquid.launcher;

import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;

/** Hidden apps and private photos, behind the phone's own lock. */
public class PrivateActivity extends Base {
    private boolean open, busy;
    private File saving;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        screen("Private space");
        if (!((KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isKeyguardSecure()) {
            toast("Set a screen lock on your phone first");
            finish();
            return;
        }
        busy = true;
        auth(() -> {
            busy = false;
            open = true;
            show();
        });
    }

    // Leaving locks it again.
    @Override
    protected void onStop() {
        super.onStop();
        if (!busy) finish();
    }

    private File folder() {
        File f = new File(getFilesDir(), "private");
        f.mkdirs();
        return f;
    }

    private void show() {
        LinearLayout list = screen("Private space");
        list.addView(label("Hidden apps", 18));
        for (Apps.App a : Apps.load(this, true)) {
            if (set("hidden").contains(a.key())) row(list, a.label, v -> Apps.open(this, a));
        }
        list.addView(label("Private photos", 18));
        TextView note = label("Added photos are copied here. Delete the originals from your gallery "
                + "yourself. Uninstalling the launcher deletes these copies.", 13);
        note.setPadding(0, dp(4), 0, dp(10));
        list.addView(note);
        row(list, "+ Add photos", v -> {
            busy = true;
            try {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 50);
            } catch (Exception e) {
                busy = false;
                toast("No photo picker found");
            }
        });
        File[] photos = folder().listFiles();
        if (photos == null) return;
        for (File f : photos) {
            ImageView picture = new ImageView(this);
            picture.setImageBitmap(load(f, 600));
            picture.setAdjustViewBounds(true);
            picture.setMaxHeight(dp(220));
            picture.setOnClickListener(v -> dialog().setTitle("Photo")
                    .setPositiveButton("Save a copy out", (d, w) -> {
                        saving = f;
                        busy = true;
                        try {
                            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                                    .setType("image/jpeg").addCategory(Intent.CATEGORY_OPENABLE)
                                    .putExtra(Intent.EXTRA_TITLE, "photo.jpg"), 51);
                        } catch (Exception e) {
                            busy = false;
                            toast("No file app found");
                        }
                    })
                    .setNegativeButton("Delete", (d, w) -> {
                        f.delete();
                        show();
                    })
                    .setNeutralButton("Close", null)
                    .show());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(10);
            list.addView(picture, lp);
        }
    }

    private Bitmap load(File f, int target) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        o.inSampleSize = Math.max(1, o.outWidth / target);
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    private void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[65536];
        for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        busy = false;
        if (!open) {
            if (result != RESULT_OK) finish();
            return;
        }
        if (result != RESULT_OK || data == null) return;
        if (request == 50) {
            int count = data.getClipData() == null ? 1 : data.getClipData().getItemCount();
            for (int i = 0; i < count; i++) {
                Uri from = data.getClipData() == null ? data.getData() : data.getClipData().getItemAt(i).getUri();
                if (from == null) continue;
                File to = new File(folder(), System.currentTimeMillis() + "_" + i);
                try (InputStream in = getContentResolver().openInputStream(from);
                     OutputStream out = new FileOutputStream(to)) {
                    copy(in, out);
                } catch (Exception e) {
                    to.delete();
                    toast("A photo couldn't be added");
                }
            }
            show();
        } else if (request == 51 && saving != null && data.getData() != null) {
            try (InputStream in = new FileInputStream(saving);
                 OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                copy(in, out);
                toast("Saved");
            } catch (Exception e) {
                toast("Couldn't save it");
            }
        }
    }
}
