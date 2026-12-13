package pomodoro.ui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import pomodoro.core.DayConfig;
import pomodoro.core.DayType;
import pomodoro.core.Goal;
import pomodoro.core.Meal;
import pomodoro.core.Peak;
import pomodoro.core.Window;

/**
 * What the setup screen is editing: plain values the controls read and write, with no JavaFX in it.
 * {@link #toConfig()} turns it into the planner's {@link DayConfig}.
 */
public final class SetupForm {

    /** One meal row. */
    public static final class MealRow {
        public final String id;
        public final String title;
        public int start;
        public int length;
        public boolean skip;

        MealRow(Meal meal) {
            this.id = meal.id();
            this.title = meal.title();
            this.start = meal.start();
            this.length = meal.length();
            this.skip = meal.skip();
        }
    }

    public int wake;
    public int finishBy;
    public final List<MealRow> meals = new ArrayList<>();
    public boolean gymOn;
    public int gymStart;
    public int gymLength;
    public boolean leisureOn;
    public int leisureStart;
    public int leisureLength;
    public int focus;
    public int shortBreak;
    public int longBreak;
    public int sessionsPerUnit;
    public int buffer;
    public final Map<DayType, Goal> goals = new EnumMap<>(DayType.class);
    public Peak peak;

    private SetupForm() {}

    public static SetupForm defaults() {
        return from(DayConfig.defaults());
    }

    public static SetupForm from(DayConfig c) {
        SetupForm f = new SetupForm();
        f.wake = c.wake();
        f.finishBy = c.finishBy();
        c.meals().forEach(m -> f.meals.add(new MealRow(m)));
        f.gymOn = c.gym().on();
        f.gymStart = c.gym().start();
        f.gymLength = c.gym().length();
        f.leisureOn = c.leisure().on();
        f.leisureStart = c.leisure().start();
        f.leisureLength = c.leisure().length();
        f.focus = c.focus();
        f.shortBreak = c.shortBreak();
        f.longBreak = c.longBreak();
        f.sessionsPerUnit = c.sessionsPerUnit();
        f.buffer = c.buffer();
        f.goals.putAll(c.goals());
        f.peak = c.peak();
        return f;
    }

    /**
     * Picks a focus length and suggests the usual rhythm for it: 25 min with a 5 min break and 3 sessions
     * to a unit, 50 min with a 10 min break and 4 to a unit.
     */
    public void chooseFocus(int minutes) {
        focus = minutes;
        if (minutes == 25) {
            shortBreak = 5;
            sessionsPerUnit = 3;
        } else if (minutes == 50) {
            shortBreak = 10;
            sessionsPerUnit = 4;
        }
    }

    /** Why the form cannot be built into a day yet, or null if it can. */
    public String problem() {
        if (finishBy <= 0) {
            return "Finish studying by needs a time after 00:00.";
        }
        for (MealRow m : meals) {
            if (m.start + m.length > 24 * 60) {
                return m.title + " runs past midnight.";
            }
        }
        if (gymOn && gymStart + gymLength > 24 * 60) {
            return "The gym session runs past midnight.";
        }
        if (leisureOn && leisureStart + leisureLength > 24 * 60) {
            return "Free time runs past midnight.";
        }
        return null;
    }

    public DayConfig toConfig() {
        String problem = problem();
        if (problem != null) {
            throw new IllegalStateException(problem);
        }
        List<Meal> mealList = meals.stream()
                .map(m -> new Meal(m.id, m.title, m.start, m.length, m.skip))
                .toList();
        return new DayConfig(wake, finishBy, mealList,
                new Window(gymOn, gymStart, gymLength),
                new Window(leisureOn, leisureStart, leisureLength),
                focus, shortBreak, longBreak, sessionsPerUnit, buffer, goals, peak);
    }
}
