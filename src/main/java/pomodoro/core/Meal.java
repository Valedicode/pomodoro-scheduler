package pomodoro.core;

/** A meal from setup. {@code skip} means the user usually misses it. */
public record Meal(String id, String title, int start, int length, boolean skip) {
    public Meal {
        if (length < 0) {
            throw new IllegalArgumentException("meal length cannot be negative");
        }
    }

    public int end() {
        return start + length;
    }
}
