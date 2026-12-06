package pomodoro.core;

import java.util.List;
import java.util.Map;

/**
 * Everything the setup screen asks for. All times are minutes since midnight.
 *
 * @param finishBy    the last study window ends here
 * @param shortBreak  break between sessions (0 for none)
 * @param longBreak   break after a full unit of sessions in a row, if it fits the gap
 * @param sessionsPerUnit sessions in one unit: the long break comes after this many in a row
 * @param buffer      empty slack after each meal and after the gym
 */
public record DayConfig(
        int wake,
        int finishBy,
        List<Meal> meals,
        Window gym,
        Window leisure,
        int focus,
        int shortBreak,
        int longBreak,
        int sessionsPerUnit,
        int buffer,
        Map<DayType, Goal> goals,
        Peak peak) {

    public DayConfig {
        if (wake < 0 || finishBy <= 0 || finishBy > 24 * 60) {
            throw new IllegalArgumentException("need 0 <= wake and 0 < finishBy <= 24:00");
        }
        if (focus <= 0) {
            throw new IllegalArgumentException("focus length must be positive");
        }
        if (shortBreak < 0 || longBreak < 0 || buffer < 0) {
            throw new IllegalArgumentException("breaks and buffer cannot be negative");
        }
        if (sessionsPerUnit < 1) {
            throw new IllegalArgumentException("a unit needs at least one session");
        }
        meals = List.copyOf(meals);
        goals = Map.copyOf(goals);
        for (DayType type : DayType.values()) {
            if (!goals.containsKey(type)) {
                throw new IllegalArgumentException("missing goals for " + type);
            }
        }
    }

    /** The example day from the design: wake 07:00, 50/10 rhythm, gym 16:30, leisure 20:30. */
    public static DayConfig defaults() {
        return new DayConfig(
                Minutes.of(7, 0),
                Minutes.of(21, 0),
                List.of(
                        new Meal("bf", "Breakfast", Minutes.of(7, 45), 30, false),
                        new Meal("lu", "Lunch", Minutes.of(12, 30), 60, false),
                        new Meal("di", "Dinner", Minutes.of(18, 30), 60, false)),
                new Window(true, Minutes.of(16, 30), 90),
                new Window(true, Minutes.of(20, 30), 90),
                50, 10, 30, 4, 10,
                Map.of(
                        DayType.NORMAL, new Goal(6, 2),
                        DayType.LIGHT, new Goal(4, 0),
                        DayType.OFF, new Goal(2, 0)),
                Peak.MORNING);
    }
}
