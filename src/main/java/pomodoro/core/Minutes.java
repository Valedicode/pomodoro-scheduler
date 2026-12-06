package pomodoro.core;

/**
 * Minutes since midnight: the only time unit the planner uses.
 * Plain ints cannot wrap past 24:00 the way {@code LocalTime} does.
 */
public final class Minutes {
    private Minutes() {}

    public static int of(int hours, int minutes) {
        return hours * 60 + minutes;
    }

    /** Parses {@code "HH:mm"}. */
    public static int parse(String hhmm) {
        String[] parts = hhmm.split(":");
        if (parts.length != 2) {
            throw new IllegalArgumentException("expected HH:mm but got: " + hhmm);
        }
        int h = Integer.parseInt(parts[0].trim());
        int m = Integer.parseInt(parts[1].trim());
        if (h < 0 || h > 24 || m < 0 || m > 59) {
            throw new IllegalArgumentException("time out of range: " + hhmm);
        }
        return of(h, m);
    }

    /** Formats as {@code "HH:mm"}. */
    public static String format(int minutes) {
        return "%02d:%02d".formatted(minutes / 60, minutes % 60);
    }
}
