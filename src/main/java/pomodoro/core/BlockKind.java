package pomodoro.core;

public enum BlockKind {
    WAKE, FOCUS, BREAK, LONG_BREAK, MEAL, GYM, EVENT, LEISURE;

    /** Focus and break blocks are the ones the timer walks through. */
    public boolean isTimed() {
        return this == FOCUS || this == BREAK || this == LONG_BREAK;
    }
}
