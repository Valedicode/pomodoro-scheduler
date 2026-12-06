package pomodoro.timer;

import java.time.LocalTime;

/**
 * The clock the timer reads, in seconds since midnight. Tests pass a manual one; the app can pass
 * an accelerated one so a demo runs 60 times faster. A day that crosses midnight is not supported.
 */
@FunctionalInterface
public interface TimeSource {

    int secondOfDay();

    /** The real time of day. */
    static TimeSource system() {
        return () -> LocalTime.now().toSecondOfDay();
    }

    /** Starts at {@code startSecondOfDay} and then runs {@code speed} times faster than real time (60: one second is one minute). */
    static TimeSource accelerated(int startSecondOfDay, double speed) {
        long startedAt = System.nanoTime();
        return () -> startSecondOfDay + (int) ((System.nanoTime() - startedAt) / 1_000_000_000.0 * speed);
    }
}
