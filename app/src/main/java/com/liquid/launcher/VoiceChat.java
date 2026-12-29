package com.liquid.launcher;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import java.util.concurrent.LinkedBlockingQueue;

/** Talking to friends: listens to the microphone and plays what they send. */
class VoiceChat {
    interface Out {
        void say(byte[] piece);
    }

    private static final int RATE = 8000, PIECE = 800;
    /** Quieter than this on average counts as silence, which is not sent. */
    private static final int QUIET = 350;

    private volatile Thread mic;
    volatile boolean muted;
    private volatile long heard;
    private final Speaker[] speakers = new Speaker[4];

    boolean talking() {
        return mic != null;
    }

    boolean hearing() {
        return !muted && System.currentTimeMillis() - heard < 400;
    }

    synchronized void startMic(Out out) {
        if (mic != null) return;
        Thread t = new Thread(() -> record(out));
        mic = t;
        t.start();
    }

    synchronized void stopMic() {
        mic = null;
    }

    private void record(Out out) {
        Thread me = Thread.currentThread();
        AudioRecord recorder = null;
        AcousticEchoCanceler echo = null;
        NoiseSuppressor hush = null;
        try {
            int least = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(least, PIECE * 4));
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) return;
            if (AcousticEchoCanceler.isAvailable()) echo = AcousticEchoCanceler.create(recorder.getAudioSessionId());
            if (echo != null) echo.setEnabled(true);
            if (NoiseSuppressor.isAvailable()) hush = NoiseSuppressor.create(recorder.getAudioSessionId());
            if (hush != null) hush.setEnabled(true);
            recorder.startRecording();
            short[] sound = new short[PIECE];
            byte[] before = null;
            int open = 0;
            while (mic == me) {
                int have = 0;
                while (have < PIECE && mic == me) {
                    int n = recorder.read(sound, have, PIECE - have);
                    if (n <= 0) return;
                    have += n;
                }
                if (mic != me) break;
                long total = 0;
                for (short s : sound) total += Math.abs(s);
                if (total / PIECE > QUIET) {
                    // The piece just before goes too, so first letters are not cut off.
                    if (open == 0 && before != null) out.say(before);
                    open = 6;
                }
                byte[] piece = Adpcm.encode(sound, PIECE);
                if (open > 0) {
                    open--;
                    out.say(piece);
                    before = null;
                } else {
                    before = piece;
                }
            }
        } catch (Exception ignored) {
            // No microphone, or another app is holding it.
        } finally {
            if (echo != null) echo.release();
            if (hush != null) hush.release();
            if (recorder != null) recorder.release();
            synchronized (this) {
                if (mic == me) mic = null;
            }
        }
    }

    /** Plays one piece from a friend: 0 is the host, 1 to 3 the others. */
    synchronized void play(int who, byte[] piece) {
        if (muted || who < 0 || who >= speakers.length || piece.length > 2000) return;
        heard = System.currentTimeMillis();
        if (speakers[who] == null) {
            speakers[who] = new Speaker();
            speakers[who].start();
        }
        // Falling behind is worse than missing a moment.
        if (speakers[who].waiting.size() > 5) speakers[who].waiting.clear();
        speakers[who].waiting.add(piece);
    }

    synchronized void release() {
        stopMic();
        for (int i = 0; i < speakers.length; i++) {
            if (speakers[i] != null) speakers[i].interrupt();
            speakers[i] = null;
        }
    }

    private static class Speaker extends Thread {
        final LinkedBlockingQueue<byte[]> waiting = new LinkedBlockingQueue<>();

        @Override
        public void run() {
            AudioTrack track = null;
            try {
                int least = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                track = new AudioTrack(
                        new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                        new AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
                        Math.max(least, PIECE * 4), AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE);
                track.play();
                while (!isInterrupted()) {
                    short[] sound = Adpcm.decode(waiting.take());
                    track.write(sound, 0, sound.length);
                }
            } catch (Exception ignored) {
                // Interrupted on leaving, or the phone has no free player.
            } finally {
                if (track != null) track.release();
            }
        }
    }
}
