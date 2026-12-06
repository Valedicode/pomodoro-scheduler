package pomodoro.core;

/** When the user is sharpest. Focus sessions that start in these hours are marked as peak. */
public enum Peak {
    MORNING(0, Minutes.of(12, 0)),
    AFTERNOON(Minutes.of(12, 0), Minutes.of(17, 0)),
    EVENING(Minutes.of(17, 0), 24 * 60);

    private final int from;
    private final int to;

    Peak(int from, int to) {
        this.from = from;
        this.to = to;
    }

    public boolean contains(int minuteOfDay) {
        return minuteOfDay >= from && minuteOfDay < to;
    }
}
