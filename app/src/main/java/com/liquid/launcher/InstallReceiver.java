package com.liquid.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Hears from Android how an update is going, and shows its confirm screen when it asks. */
public class InstallReceiver extends BroadcastReceiver {
    interface Listener {
        void failed(String why);
    }

    /** Set by the update pop-up while it is open, to show why an install failed. */
    static Listener listener;

    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context c, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            try {
                c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception e) {
                tell(c, "Android couldn't open its install screen");
            }
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            String why = status == PackageInstaller.STATUS_FAILURE_ABORTED ? "The install was cancelled"
                    : status == PackageInstaller.STATUS_FAILURE_BLOCKED ? "The phone blocked the install"
                    : status == PackageInstaller.STATUS_FAILURE_STORAGE ? "Not enough storage space"
                    : status == PackageInstaller.STATUS_FAILURE_CONFLICT
                    || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE
                    ? "The update doesn't match the installed app" : "The update couldn't be installed";
            String more = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            tell(c, more == null ? why : why + " (" + more + ")");
        }
    }

    private void tell(Context c, String why) {
        Toast.makeText(c, why, Toast.LENGTH_LONG).show();
        if (listener != null) listener.failed(why);
    }
}
