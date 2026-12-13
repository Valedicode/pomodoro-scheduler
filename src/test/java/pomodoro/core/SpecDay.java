package pomodoro.core;

import java.util.Map;

/**
 * The spec's example day: the default setup with the spec's goals (a normal day of 6 core and 2 stretch
 * sessions) and its unit of 4 sessions. The app's own default is now 8 core, no stretch and 3 sessions to a
 * unit, so the golden test and tests about stretch sessions use this.
 */
public final class SpecDay {
    private SpecDay() {}

    public static DayConfig config() {
        DayConfig c = DayConfig.defaults();
        return new DayConfig(c.wake(), c.finishBy(), c.meals(), c.gym(), c.leisure(), c.focus(), c.shortBreak(),
                c.longBreak(), 4, c.buffer(),
                Map.of(DayType.NORMAL, new Goal(6, 2), DayType.LIGHT, new Goal(4, 0), DayType.OFF, new Goal(2, 0)),
                c.peak());
    }
}
