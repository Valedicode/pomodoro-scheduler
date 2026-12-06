package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ChimeTest {
    @Test
    void theChimeIsAShortSoundThatStartsAndEndsQuietly() {
        byte[] pcm = Chime.samples();

        double seconds = pcm.length / 2.0 / Chime.SAMPLE_RATE;
        assertTrue(seconds > 0.5 && seconds < 1.5, "chime is " + seconds + " s");
        assertEquals(0, pcm[0]);                                   // fades in: no click at the start
        short last = (short) ((pcm[pcm.length - 1] << 8) | (pcm[pcm.length - 2] & 0xFF));
        assertTrue(Math.abs(last) < 2000, "ends at " + last);      // faded out
        boolean loud = false;
        for (int i = 0; i + 1 < pcm.length; i += 2) {
            loud |= Math.abs((short) ((pcm[i + 1] << 8) | (pcm[i] & 0xFF))) > 5000;
        }
        assertTrue(loud);
    }
}
