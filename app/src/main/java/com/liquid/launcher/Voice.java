package com.liquid.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.widget.Toast;
import java.util.Locale;
import java.util.Set;

/** Speaks the launcher's messages with the phone's own speech engine, in a soft female voice. */
class Voice {
    static final String WELCOME = "Welcome to Liquid Glass Launcher. We thank you for downloading. "
            + "We hope you like it.";
    static final String UPDATE = "A new update is available. Please kindly download it.";

    static final String CHECKING = "Checking for updates.";
    static final String LATEST = "You have the latest version.";

    // Each message in Japanese, French, Spanish and Chinese.
    private static final String[][] SPOKEN = {
            {WELCOME,
                    "リキッドグラスランチャーへようこそ。ダウンロードありがとうございます。気に入っていただけると嬉しいです。",
                    "Bienvenue sur Liquid Glass Launcher. Merci de l'avoir téléchargé. Nous espérons qu'il vous plaira.",
                    "Bienvenido a Liquid Glass Launcher. Gracias por descargarlo. Esperamos que te guste.",
                    "欢迎使用液态玻璃启动器。感谢您的下载，希望您喜欢。"},
            {UPDATE,
                    "新しいアップデートがあります。ダウンロードしてください。",
                    "Une nouvelle mise à jour est disponible. Veuillez la télécharger.",
                    "Hay una nueva actualización disponible. Por favor, descárgala.",
                    "有新的更新可用，请下载。"},
            {CHECKING, "アップデートを確認しています。", "Recherche de mises à jour.",
                    "Buscando actualizaciones.", "正在检查更新。"},
            {LATEST, "最新バージョンです。", "Vous avez la dernière version.",
                    "Tienes la última versión.", "您使用的是最新版本。"}};

    private static TextToSpeech speech;
    private static boolean ready;
    private static final java.util.List<String> waiting = new java.util.ArrayList<>();
    // Names used by common speech engines for their female English voices.
    private static final String[] FEMALE = {"female", "-sfg", "-tpf", "-iob", "-iog", "-tpc", "-gba", "-gbc", "-gbg"};

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("launcher", Context.MODE_PRIVATE);
    }

    /** Once after the app is installed or updated, and once after each restart of the phone. */
    static void welcome(Context c) {
        String now = "";
        try {
            now = String.valueOf(c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime);
        } catch (Exception ignored) {}
        if (Build.VERSION.SDK_INT >= 24) {
            now += ":" + android.provider.Settings.Global.getInt(c.getContentResolver(),
                    android.provider.Settings.Global.BOOT_COUNT, 0);
        }
        if (now.equals(prefs(c).getString("greeted", ""))) return;
        prefs(c).edit().putString("greeted", now).apply();
        say(c, WELCOME, false);
    }

    /** Stays quiet if voice messages are off, or the phone is silenced and nobody asked to hear it. */
    static void say(Context context, String words, boolean asked) {
        final Context c = context.getApplicationContext();
        if (!prefs(c).getBoolean("voice", true)) return;
        AudioManager audio = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (!asked && audio.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) return;
        if (speech != null) {
            // Already talking or starting up: say this one afterwards.
            if (ready) speak(c, words);
            else waiting.add(words);
            return;
        }
        waiting.add(words);
        speech = new TextToSpeech(c, status -> new Handler(Looper.getMainLooper()).post(() -> {
            if (status != TextToSpeech.SUCCESS || speech == null) {
                if (asked) Toast.makeText(c, "No speech engine on this phone", Toast.LENGTH_SHORT).show();
                if (speech != null) speech.shutdown();
                speech = null;
                waiting.clear();
                return;
            }
            ready = true;
            for (String next : waiting) speak(c, next);
            waiting.clear();
        }));
    }

    private static void speak(Context c, String words) {
        Locale locale = Lang.locale(c);
        // Fall back to English if the speech engine doesn't have the language.
        if (locale != null && speech.setLanguage(locale) >= TextToSpeech.LANG_AVAILABLE) {
            for (String[] row : SPOKEN) {
                if (row[0].equals(words)) {
                    words = row[Lang.chosen(c) - 1];
                    break;
                }
            }
        } else {
            locale = Locale.US;
            speech.setLanguage(locale);
        }
        try {
            Set<android.speech.tts.Voice> voices = speech.getVoices();
            android.speech.tts.Voice chosen = null;
            for (String mark : FEMALE) {
                for (android.speech.tts.Voice v : voices) {
                    String name = v.getName().toLowerCase(Locale.US);
                    if (chosen == null && v.getLocale().getLanguage().equals(locale.getLanguage()) && name.contains(mark)
                            && !name.contains("male_") && !v.isNetworkConnectionRequired()) chosen = v;
                }
            }
            if (chosen != null) speech.setVoice(chosen);
        } catch (Exception ignored) {
            // Some engines can't list voices; their default is used.
        }
        // A little higher and slower sounds gentler.
        speech.setPitch(1.12f);
        speech.setSpeechRate(.9f);
        speech.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {}
            @Override public void onError(String id) { finished(); }
            @Override public void onDone(String id) { finished(); }
        });
        speech.speak(words, TextToSpeech.QUEUE_ADD, null, "liquid");
    }

    private static void finished() {
        new Handler(Looper.getMainLooper()).post(() -> {
            if (speech != null && !speech.isSpeaking()) {
                speech.shutdown();
                speech = null;
                ready = false;
            }
        });
    }
}
