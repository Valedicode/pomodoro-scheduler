package pomodoro.core;

/** An optional stretch of the day that can be switched off, like the gym or leisure. */
public record Window(boolean on, int start, int length) {
    public Window {
        if (length < 0) {
            throw new IllegalArgumentException("length cannot be negative");
        }
    }

    public int end() {
        return start + length;
    }
}
