package pomodoro.core;

/** A one-off appointment today. Sessions flow around it. */
public record FixedEvent(String id, String name, int start, int end) {
    public FixedEvent {
        if (end <= start) {
            throw new IllegalArgumentException("event must end after it starts: " + name);
        }
    }
}
