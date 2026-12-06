package pomodoro.ui;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineUnavailableException;

/**
 * A short two-note chime for when a block ends, made from sine waves so no sound file has to be
 * shipped. It plays in the background; with no audio device it quietly does nothing.
 */
final class Chime {
    static final float SAMPLE_RATE = 44_100f;

    private Chime() {}

    static void play() {
        Thread t = new Thread(Chime::playNow, "chime");
        t.setDaemon(true);
        t.start();
    }

    private static void playNow() {
        byte[] pcm = samples();
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
        try (Clip clip = AudioSystem.getClip()) {
            clip.open(format, pcm, 0, pcm.length);
            clip.start();
            Thread.sleep(900);          // let it finish before the clip is closed
        } catch (LineUnavailableException | IllegalArgumentException e) {
            // no audio device: the screen prompt is still there
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Two notes, E5 then A5, each fading out; 16-bit little-endian mono. */
    static byte[] samples() {
        byte[] first = note(659.25, 0.30);
        byte[] second = note(880.00, 0.45);
        byte[] all = new byte[first.length + second.length];
        System.arraycopy(first, 0, all, 0, first.length);
        System.arraycopy(second, 0, all, first.length, second.length);
        return all;
    }

    private static byte[] note(double hertz, double seconds) {
        int n = (int) (SAMPLE_RATE * seconds);
        byte[] out = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double attack = Math.min(1, i / (SAMPLE_RATE * 0.01));          // 10 ms fade-in avoids a click
            double decay = Math.exp(-5.0 * i / n);
            short v = (short) (Math.sin(2 * Math.PI * hertz * t) * 0.35 * attack * decay * Short.MAX_VALUE);
            out[2 * i] = (byte) (v & 0xFF);
            out[2 * i + 1] = (byte) ((v >> 8) & 0xFF);
        }
        return out;
    }
}
