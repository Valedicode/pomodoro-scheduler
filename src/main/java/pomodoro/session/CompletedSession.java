package pomodoro.session;

/**
 * A focus session the timer ran to its end. Times are seconds since midnight.
 *
 * @param focusSeconds time actually spent focusing: pauses and waiting on the prompt are not included
 */
public record CompletedSession(int session, boolean stretch, boolean shortened,
        int startSecond, int endSecond, int focusSeconds) {}
