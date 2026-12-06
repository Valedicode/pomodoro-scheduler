package pomodoro.timer;

import pomodoro.core.Minutes;

/** A clock the test moves by hand. */
final class ManualTimeSource implements TimeSource {
    private int seconds;

    ManualTimeSource(String hhmm) {
        seconds = Minutes.parse(hhmm) * 60;
    }

    @Override
    public int secondOfDay() {
        return seconds;
    }

    void advanceMinutes(int minutes) {
        seconds += minutes * 60;
    }

    void advanceSeconds(int s) {
        seconds += s;
    }

    /** Moves forward to the given minute of the day if it is later than now; never backwards. */
    void atLeast(int minuteOfDay) {
        seconds = Math.max(seconds, minuteOfDay * 60);
    }
}
