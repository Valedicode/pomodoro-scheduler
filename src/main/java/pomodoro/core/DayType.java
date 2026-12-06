package pomodoro.core;

/** The kind of day the user has today. Light and Off days start their free evening earlier. */
public enum DayType {
    NORMAL("Normal", null),
    LIGHT("Light", Minutes.of(20, 0)),
    OFF("Off / going out", Minutes.of(19, 30));

    private final String label;
    private final Integer leisureStart;

    DayType(String label, Integer leisureStart) {
        this.label = label;
        this.leisureStart = leisureStart;
    }

    public String label() {
        return label;
    }

    /** Latest start of the leisure window on this day type, or null to use the one from setup. */
    Integer leisureStart() {
        return leisureStart;
    }
}
