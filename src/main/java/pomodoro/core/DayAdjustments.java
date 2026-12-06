package pomodoro.core;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What changes today without touching the setup: the "Adjust today" panel.
 *
 * @param wake         when the user actually got up (used only when {@code startAt} is null: the spec's example day)
 * @param lateMinutes  "Push back": delays the first session (the UI caps it at 180)
 * @param skippedMeals ids of meals skipped today; starts from the ones ticked in setup
 * @param sessionLengths manual lengths in minutes for single sessions, by session number: the user made
 *                     a session shorter (or longer) than the usual one, for example to fit a gap
 * @param startAt      when the plan starts, or null to plan from {@code wake}. With a start time the plan
 *                     runs from it to the finish time: no wake-up block, the first session starts right
 *                     at it, and meals, gym and events that are already over are left out.
 */
public record DayAdjustments(
        DayType dayType,
        int wake,
        int lateMinutes,
        boolean dropStretch,
        Set<String> skippedMeals,
        List<FixedEvent> events,
        Integer startAt,
        Map<Integer, Integer> sessionLengths) {

    /** Shortest and longest session the user can set by hand, in minutes. */
    public static final int MIN_SESSION = 5;
    public static final int MAX_SESSION = 180;

    /** Without manual session lengths. */
    public DayAdjustments(DayType dayType, int wake, int lateMinutes, boolean dropStretch, Set<String> skippedMeals,
            List<FixedEvent> events, Integer startAt) {
        this(dayType, wake, lateMinutes, dropStretch, skippedMeals, events, startAt, Map.of());
    }

    /** Plans from the wake-up time, as in the spec's example day. */
    public DayAdjustments(DayType dayType, int wake, int lateMinutes, boolean dropStretch, Set<String> skippedMeals,
            List<FixedEvent> events) {
        this(dayType, wake, lateMinutes, dropStretch, skippedMeals, events, null);
    }

    public DayAdjustments {
        if (lateMinutes < 0) {
            throw new IllegalArgumentException("lateMinutes cannot be negative");
        }
        skippedMeals = Set.copyOf(skippedMeals);
        events = List.copyOf(events);
        sessionLengths = Map.copyOf(sessionLengths);
        sessionLengths.forEach((session, minutes) -> {
            if (minutes < MIN_SESSION || minutes > MAX_SESSION) {
                throw new IllegalArgumentException("session " + session + " cannot be " + minutes + " minutes");
            }
        });
    }

    /** A normal day with nothing adjusted yet. */
    public static DayAdjustments defaults(DayConfig config) {
        Set<String> skipped = config.meals().stream()
                .filter(Meal::skip)
                .map(Meal::id)
                .collect(Collectors.toSet());
        return new DayAdjustments(DayType.NORMAL, config.wake(), 0, false, skipped, List.of());
    }

    /** A normal day that starts at {@code startAt} (minutes since midnight), usually the time it is now. */
    public static DayAdjustments startingAt(DayConfig config, int startAt) {
        DayAdjustments d = defaults(config);
        return new DayAdjustments(d.dayType(), d.wake(), 0, false, d.skippedMeals(), d.events(), startAt, Map.of());
    }
}
