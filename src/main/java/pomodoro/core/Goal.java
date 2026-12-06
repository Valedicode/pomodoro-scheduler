package pomodoro.core;

/** Sessions wanted on a day type: core ones make a good day, stretch ones are a bonus. */
public record Goal(int core, int stretch) {
    public Goal {
        if (core < 0 || stretch < 0) {
            throw new IllegalArgumentException("goal counts cannot be negative");
        }
    }
}
