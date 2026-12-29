package com.liquid.launcher;

import android.app.Application;
import android.os.Build;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;

/** Notes down what went wrong if the launcher stops, so it can be reported. */
public class App extends Application {
    static File crashFile(android.content.Context c) { return new File(c.getFilesDir(), "crash.txt"); }

    @Override
    public void onCreate() {
        super.onCreate();
        Lang.start(this);
        final Thread.UncaughtExceptionHandler next = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try (FileOutputStream out = new FileOutputStream(crashFile(this))) {
                StringWriter trace = new StringWriter();
                error.printStackTrace(new PrintWriter(trace));
                String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
                out.write(("Version " + version + ", " + Build.MANUFACTURER + " " + Build.MODEL
                        + ", Android " + Build.VERSION.RELEASE + "\n\n" + trace).getBytes("UTF-8"));
            } catch (Exception ignored) {}
            // Let Android close the app as it normally would.
            if (next != null) next.uncaughtException(thread, error);
        });
    }
}
