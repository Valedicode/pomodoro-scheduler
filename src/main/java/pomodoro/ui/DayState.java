package pomodoro.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import pomodoro.core.Block;
import pomodoro.core.BlockKind;
import pomodoro.core.DayAdjustments;
import pomodoro.core.DayConfig;
import pomodoro.core.DayType;
import pomodoro.core.FixedEvent;
import pomodoro.core.Goal;
import pomodoro.core.Meal;
import pomodoro.core.Minutes;
import pomodoro.core.Plan;
import pomodoro.session.CompletedSession;
import pomodoro.session.SessionStore;
import pomodoro.timer.PomodoroTimer;
import pomodoro.timer.PomodoroTimer.State;
import pomodoro.timer.TimeSource;

/**
 * Everything the day screen shows and does, as plain data and text, so it can be tested without JavaFX.
 * It owns today's adjustments and session topics, and hands them to the timer. The view only draws it.
 */
public final class DayState {
    public enum Phase { FOCUS, BREAK, DONE }

    public record MealChip(String id, String label, boolean skipped, boolean auto) {}

    public record Pip(boolean done, boolean current, boolean stretch) {}

    /**
     * What the break prompt says. {@code startLabel} is null when nothing follows;
     * {@code extendWhat} is "session" or "break", whichever the extra time would go to.
     */
    public record Prompt(String title, String message, String startLabel, String extendWhat, boolean startDisabled,
            String extendNote, int extendFree) {
        public Prompt(String title, String message, String startLabel, String extendWhat, boolean startDisabled) {
            this(title, message, startLabel, extendWhat, startDisabled, null, -1);
        }

        public Prompt(String title, String message, String startLabel, String extendWhat) {
            this(title, message, startLabel, extendWhat, false);
        }

        /** True when adding this many minutes would run into the fixed block that is coming up. */
        public boolean runsInto(int minutes) {
            return extendFree >= 0 && minutes > extendFree;
        }
    }

    public static final int PUSH_STEP = 30;
    public static final int MAX_PUSH = 180;

    private DayConfig config;
    private final PomodoroTimer timer;
    private final SessionStore store;
    private final Map<Integer, String> topics = new HashMap<>();
    private DayAdjustments adjustments;
    private int eventCounter;
    private boolean sound = true;
    private Runnable onBlockEnd = () -> {};
    private State lastState;
    private final TimeSource clock;

    public DayState(DayConfig config, TimeSource time, SessionStore store) {
        this.config = config;
        this.clock = time;
        this.store = store;
        this.adjustments = DayAdjustments.startingAt(config, time.secondOfDay() / 60);
        this.timer = new PomodoroTimer(config, adjustments, time, store);
        this.lastState = timer.state();
        timer.addListener(this::watchForBlockEnd);
    }

    /** Whether the end of a block makes a sound. On by default. */
    public boolean soundEnabled() {
        return sound;
    }

    public void setSoundEnabled(boolean on) {
        sound = on;
    }

    /** What to do when a block runs out, if sound is on. The view plays the chime; tests count calls. */
    public void setOnBlockEnd(Runnable action) {
        onBlockEnd = action;
    }

    private void watchForBlockEnd() {
        State now = timer.state();
        if (now == State.PROMPT && lastState != State.PROMPT) {
            if (sound) {
                onBlockEnd.run();
            }
            celebrateIfDue();
        }
        lastState = now;
    }

    // ---- celebrations ----------------------------------------------------------------------

    public enum CelebrationKind { SESSION, DAY }

    /** What the little celebration says when a session is done, or when the last block of the day is. */
    public record Celebration(CelebrationKind kind, String title, String detail) {}

    private final Set<Integer> celebrated = new HashSet<>();
    private boolean dayCelebrated;
    private final java.util.List<java.util.function.Consumer<Celebration>> celebrateListeners = new ArrayList<>();

    /** Replaces every listener with this one (or with none); tests and a single screen use it. */
    public void setOnCelebrate(java.util.function.Consumer<Celebration> action) {
        celebrateListeners.clear();
        if (action != null) {
            celebrateListeners.add(action);
        }
    }

    /** Adds a listener for when a session is completed or the day is done. Each happens once, however often time is added. */
    public void addOnCelebrate(java.util.function.Consumer<Celebration> action) {
        celebrateListeners.add(action);
    }

    public void removeOnCelebrate(java.util.function.Consumer<Celebration> action) {
        celebrateListeners.remove(action);
    }

    private void fire(Celebration c) {
        for (var listener : java.util.List.copyOf(celebrateListeners)) {
            listener.accept(c);
        }
    }

    private void celebrateIfDue() {
        Block ended = timer.current();
        if (ended == null) {
            return;
        }
        boolean focus = ended.kind() == BlockKind.FOCUS;
        boolean newSession = focus && celebrated.add(ended.session());
        if (timer.next() == null && !dayCelebrated) {
            dayCelebrated = true;
            int seconds = store.sessions().stream().mapToInt(pomodoro.session.CompletedSession::focusSeconds).sum();
            fire(new Celebration(CelebrationKind.DAY, "What a day!",
                    "Pomo evolved! " + store.completed() + " sessions and " + (seconds / 3600) + " h "
                            + "%02d".formatted(seconds / 60 % 60) + " min of focus."));
        } else if (newSession) {
            Plan plan = timer.plan();
            String detail = goalReached(plan)
                    ? "Daily goal reached! All " + plan.coreSessions() + " core sessions are done."
                    : "Pomo gained " + ended.duration() + " min of focus! " + store.completedCore() + " of "
                            + plan.coreSessions() + " core sessions done.";
            fire(new Celebration(CelebrationKind.SESSION, "Session " + ended.session() + " complete!",
                    detail));
        }
    }

    private void forgetCelebrations() {
        celebrated.clear();
        dayCelebrated = false;
    }

    public PomodoroTimer timer() {
        return timer;
    }

    public DayConfig config() {
        return config;
    }

    public DayAdjustments adjustments() {
        return adjustments;
    }

    /**
     * Takes a changed setup and keeps today: sessions done, the running block, topics and today's
     * adjustments stay; the blocks still to come are planned again. A meal whose "skip" tick changed in
     * setup follows the new tick; the others keep what was chosen today.
     */
    public void updateConfig(DayConfig updated) {
        Set<String> skipped = new HashSet<>(adjustments.skippedMeals());
        for (Meal m : updated.meals()) {
            Meal before = config.meals().stream().filter(o -> o.id().equals(m.id())).findFirst().orElse(null);
            if (before == null || before.skip() != m.skip()) {
                if (m.skip()) {
                    skipped.add(m.id());
                } else {
                    skipped.remove(m.id());
                }
            }
        }
        skipped.removeIf(id -> updated.meals().stream().noneMatch(m -> m.id().equals(id)));
        config = updated;
        adjustments = copy(adjustments.dayType(), adjustments.wake(), adjustments.lateMinutes(),
                adjustments.dropStretch(), skipped, adjustments.events());
        timer.setAdjustments(adjustments);
        timer.setConfig(updated);
    }

    // ---- today's adjustments ---------------------------------------------------------------

    public void setDayType(DayType type) {
        apply(copy(type, adjustments.wake(), adjustments.lateMinutes(), adjustments.dropStretch(),
                adjustments.skippedMeals(), adjustments.events()));
    }

    /** Moves the start of the plan (minutes since midnight). Blocks already over by then drop out. */
    public void setStart(int minutes) {
        apply(new DayAdjustments(adjustments.dayType(), adjustments.wake(), adjustments.lateMinutes(),
                adjustments.dropStretch(), adjustments.skippedMeals(), adjustments.events(), minutes,
                adjustments.sessionLengths(), adjustments.moved()));
    }

    public void pushBack() {
        apply(copy(adjustments.dayType(), adjustments.wake(), Math.min(MAX_PUSH, adjustments.lateMinutes() + PUSH_STEP),
                adjustments.dropStretch(), adjustments.skippedMeals(), adjustments.events()));
    }

    public void undoPush() {
        apply(copy(adjustments.dayType(), adjustments.wake(), 0, adjustments.dropStretch(),
                adjustments.skippedMeals(), adjustments.events()));
    }

    public void toggleDropStretch() {
        apply(copy(adjustments.dayType(), adjustments.wake(), adjustments.lateMinutes(),
                !adjustments.dropStretch(), adjustments.skippedMeals(), adjustments.events()));
    }

    /** Skips or un-skips a meal. A meal skipped automatically because of a late wake-up cannot be toggled. */
    public void toggleMeal(String id) {
        if (isOver(id)) {
            return;
        }
        Set<String> skipped = new HashSet<>(adjustments.skippedMeals());
        if (!skipped.remove(id)) {
            skipped.add(id);
        }
        apply(copy(adjustments.dayType(), adjustments.wake(), adjustments.lateMinutes(), adjustments.dropStretch(),
                skipped, adjustments.events()));
    }

    /** Adds a one-off event. The length is kept between 15 minutes and 8 hours, and the event ends by midnight. */
    public void addEvent(String name, int start, int length) {
        int begin = Math.max(0, Math.min(start, 24 * 60 - 15));
        int end = Math.min(24 * 60, begin + Math.max(15, Math.min(480, length)));
        String label = name == null || name.isBlank() ? "Event" : name.trim();
        List<FixedEvent> events = new ArrayList<>(adjustments.events());
        events.add(new FixedEvent("e" + (++eventCounter), label, begin, end));
        apply(copy(adjustments.dayType(), adjustments.wake(), adjustments.lateMinutes(), adjustments.dropStretch(),
                adjustments.skippedMeals(), events));
    }

    /** Changes an event's name, start and length. The same limits as when adding one apply. */
    public void updateEvent(String id, String name, int start, int length) {
        int begin = Math.max(0, Math.min(start, 24 * 60 - 15));
        int end = Math.min(24 * 60, begin + Math.max(15, Math.min(480, length)));
        String label = name == null || name.isBlank() ? "Event" : name.trim();
        List<FixedEvent> events = new ArrayList<>(adjustments.events());
        events.replaceAll(e -> e.id().equals(id) ? new FixedEvent(id, label, begin, end) : e);
        apply(copy(adjustments.dayType(), adjustments.wake(), adjustments.lateMinutes(), adjustments.dropStretch(),
                adjustments.skippedMeals(), events));
    }

    /** The usual focus length from setup, in minutes. */
    public int usualFocus() {
        return config.focus();
    }

    /**
     * Minutes from this block's start to the next fixed block (meal, gym, event, leisure), or to the
     * finish time when none follows. Zero when it is not a length a session can have, so there is
     * nothing sensible to "fill".
     */
    public int gapFrom(pomodoro.core.Block block) {
        int end = timer.plan().blocks().stream()
                .filter(b -> !b.kind().isTimed() && b.kind() != pomodoro.core.BlockKind.WAKE && b.start() >= block.end())
                .mapToInt(pomodoro.core.Block::start).min().orElse(config.finishBy());
        int gap = Math.min(end, config.finishBy()) - block.start();
        return gap >= DayAdjustments.MIN_SESSION && gap <= DayAdjustments.MAX_SESSION ? gap : 0;
    }

    /** The manual length of a session that has not started, or null when it has the usual length. */
    public Integer sessionLength(int session) {
        return adjustments.sessionLengths().get(session);
    }

    /**
     * Sets a session's length by hand, for example a shorter one that fits a gap the usual one does not.
     * Null (or the usual length) goes back to normal. Kept between 5 and 180 minutes.
     */
    public void setSessionLength(int session, Integer minutes) {
        java.util.Map<Integer, Integer> lengths = new java.util.HashMap<>(adjustments.sessionLengths());
        if (minutes == null || minutes == config.focus()) {
            lengths.remove(session);
        } else {
            lengths.put(session, Math.max(DayAdjustments.MIN_SESSION, Math.min(DayAdjustments.MAX_SESSION, minutes)));
        }
        apply(new DayAdjustments(adjustments.dayType(), adjustments.wake(), adjustments.lateMinutes(),
                adjustments.dropStretch(), adjustments.skippedMeals(), adjustments.events(), adjustments.startAt(),
                lengths, adjustments.moved()));
    }

    public void removeEvent(String id) {
        List<FixedEvent> events = new ArrayList<>(adjustments.events());
        events.removeIf(e -> e.id().equals(id));
        apply(copy(adjustments.dayType(), adjustments.wake(), adjustments.lateMinutes(), adjustments.dropStretch(),
                adjustments.skippedMeals(), events));
    }

    private DayAdjustments copy(DayType type, int wake, int late, boolean dropStretch, Set<String> skipped,
            List<FixedEvent> events) {
        return new DayAdjustments(type, wake, late, dropStretch, skipped, events, adjustments.startAt(),
                adjustments.sessionLengths(), adjustments.moved());
    }

    // ---- dragging blocks around ------------------------------------------------------------

    /**
     * True when the user may pick this block up and drop it on another one: a session that has not
     * started, or a meal, the gym, an event or the leisure window that has not started yet. Breaks
     * follow the sessions, so they are not dragged.
     */
    public boolean canDrag(Block b) {
        if (b == null) {
            return false;
        }
        return switch (b.kind()) {
            case FOCUS -> timer.status(b) == PomodoroTimer.Status.TODO;
            case MEAL, GYM, EVENT, LEISURE -> b.start() * 60 > clock.secondOfDay() && fixedId(b) != null;
            default -> false;
        };
    }

    /** True when {@code dragged} can be dropped on {@code target}: both can move and they are not the same block. */
    public boolean canSwap(Block dragged, Block target) {
        return canDrag(dragged) && canDrag(target) && !dragged.equals(target);
    }

    /**
     * Lets two blocks trade places, for today only.
     * <ul>
     *   <li>Two sessions swap what belongs to them: the topic and a length set by hand. Sessions are
     *       numbered in order, so that is the same as swapping their spots.
     *   <li>A fixed block and a session: the fixed block moves to the session's spot (it starts where
     *       the session started or, if it was earlier, ends where the session ended); the sessions
     *       flow into the time it left.
     *   <li>Two fixed blocks: the later one starts where the earlier one started, and the earlier one
     *       ends where the later one ended.
     * </ul>
     * Nothing moves before now. The setup keeps its own times.
     */
    public void swap(Block dragged, Block target) {
        if (!canSwap(dragged, target)) {
            return;
        }
        if (dragged.kind() == BlockKind.FOCUS && target.kind() == BlockKind.FOCUS) {
            swapSessions(dragged.session(), target.session());
            return;
        }
        Block early = dragged.start() <= target.start() ? dragged : target;
        Block late = early == dragged ? target : dragged;
        Map<Block, Integer> moves = new HashMap<>();
        if (late.kind() != BlockKind.FOCUS) {
            moves.put(late, early.start());
        }
        if (early.kind() != BlockKind.FOCUS) {
            moves.put(early, late.end() - early.duration());
        }
        moveFixed(moves);
    }

    private void swapSessions(int a, int b) {
        String topicA = topic(a);
        setTopic(a, topic(b));
        setTopic(b, topicA);
        Map<Integer, Integer> lengths = new HashMap<>(adjustments.sessionLengths());
        Integer lengthA = lengths.remove(a);
        Integer lengthB = lengths.remove(b);
        if (lengthB != null) {
            lengths.put(a, lengthB);
        }
        if (lengthA != null) {
            lengths.put(b, lengthA);
        }
        apply(new DayAdjustments(adjustments.dayType(), adjustments.wake(), adjustments.lateMinutes(),
                adjustments.dropStretch(), adjustments.skippedMeals(), adjustments.events(), adjustments.startAt(),
                lengths, adjustments.moved()));
    }

    /** Moves fixed blocks to new start times (kept from now to midnight), all in one re-plan. */
    private void moveFixed(Map<Block, Integer> moves) {
        int earliest = (clock.secondOfDay() + 59) / 60;
        Map<String, Integer> moved = new HashMap<>(adjustments.moved());
        List<FixedEvent> events = new ArrayList<>(adjustments.events());
        moves.forEach((block, wanted) -> {
            int start = Math.max(earliest, Math.min(wanted, 24 * 60 - block.duration()));
            String id = fixedId(block);
            if (block.kind() == BlockKind.EVENT) {
                events.replaceAll(e -> e.id().equals(id)
                        ? new FixedEvent(id, e.name(), start, start + (e.end() - e.start())) : e);
            } else {
                moved.put(id, start);
            }
        });
        apply(new DayAdjustments(adjustments.dayType(), adjustments.wake(), adjustments.lateMinutes(),
                adjustments.dropStretch(), adjustments.skippedMeals(), events, adjustments.startAt(),
                adjustments.sessionLengths(), moved));
    }

    /** The id a fixed block is moved by: a meal's or an event's id, or the gym's or leisure's key; null if unknown. */
    private String fixedId(Block b) {
        return switch (b.kind()) {
            case MEAL -> config.meals().stream().filter(m -> m.title().equals(b.title()))
                    .map(Meal::id).findFirst().orElse(null);
            case GYM -> DayAdjustments.GYM;
            case LEISURE -> DayAdjustments.LEISURE;
            case EVENT -> adjustments.events().stream()
                    .filter(e -> e.start() == b.start() && e.end() == b.end() && e.name().equals(b.title()))
                    .map(FixedEvent::id).findFirst().orElse(null);
            default -> null;
        };
    }

    private void apply(DayAdjustments updated) {
        adjustments = updated;
        timer.setAdjustments(updated);
    }

    // ---- texts for the adjust panel --------------------------------------------------------

    public String dayHint() {
        Goal g = config.goals().get(adjustments.dayType());
        String core = g.core() + " core session" + (g.core() == 1 ? "" : "s");
        return switch (adjustments.dayType()) {
            case NORMAL -> g.stretch() > 0 ? core + " plus " + g.stretch() + " stretch." : core + ", no stretch.";
            case LIGHT -> (g.stretch() > 0 ? core + " plus " + g.stretch() + " stretch." : core + ", no stretch.")
                    + " A longer free evening.";
            case OFF -> core + (g.stretch() > 0 ? " plus " + g.stretch() + " stretch" : "")
                    + ", then the day is yours.";
        };
    }

    public int start() {
        return adjustments.startAt();
    }

    public String startHint() {
        List<String> over = config.meals().stream()
                .filter(m -> isOver(m.id()))
                .map(m -> m.title().toLowerCase())
                .toList();
        if (over.isEmpty()) {
            return "The plan runs from here to " + Minutes.format(config.finishBy()) + ".";
        }
        return "Already over, so left out: " + String.join(" and ", over) + ".";
    }

    /** A meal that is not in the plan although it was not skipped on purpose: its time has passed. */
    private boolean isOver(String mealId) {
        if (adjustments.skippedMeals().contains(mealId)) {
            return false;
        }
        Meal meal = config.meals().stream().filter(m -> m.id().equals(mealId)).findFirst().orElse(null);
        return meal != null && timer.plan().blocks().stream()
                .noneMatch(b -> b.kind() == BlockKind.MEAL && b.title().equals(meal.title()));
    }

    public String lateHint() {
        int late = adjustments.lateMinutes();
        return (late > 0 ? "Day pushed back " + late + " min. " : "Pushes the day back. ")
                + "Sessions that no longer fit drop from the end, stretch first.";
    }

    public List<MealChip> mealChips() {
        List<MealChip> chips = new ArrayList<>();
        for (Meal m : config.meals()) {
            boolean auto = isOver(m.id());
            boolean manual = adjustments.skippedMeals().contains(m.id());
            String label = auto ? m.title() + " already over"
                    : manual ? m.title() + " skipped"
                    : "Skip " + m.title().toLowerCase();
            chips.add(new MealChip(m.id(), label, auto || manual, auto));
        }
        return chips;
    }

    public String planSummary(Plan plan) {
        return plan.placed() + " session" + (plan.placed() == 1 ? "" : "s") + " planned · "
                + plan.coreSessions() + " core"
                + (plan.stretchSessions() > 0 ? " + " + plan.stretchSessions() + " stretch" : "")
                + " · " + config.focus() + " min focus, " + config.shortBreak() + " min break";
    }

    /** A warning when fewer sessions fit than the core goal, else null. */
    public String planWarning(Plan plan) {
        return plan.fitsCore() ? null
                : "Only " + plan.placed() + " of " + plan.coreTarget()
                        + " core sessions fit today. Try a lighter day type or move an event.";
    }

    // ---- topics ----------------------------------------------------------------------------

    public String topic(int session) {
        return topics.getOrDefault(session, "");
    }

    public void setTopic(int session, String text) {
        topics.put(session, text == null ? "" : text);
    }

    // ---- the timer card --------------------------------------------------------------------

    /** The block the card is about: the running one, else the one that starts next; null when the day is over. */
    private Block shown() {
        State state = timer.state();
        return state == State.RUNNING || state == State.PAUSED ? timer.current() : timer.next();
    }

    public Phase phase() {
        Block b = shown();
        if (b == null) {
            return Phase.DONE;
        }
        return b.kind() == BlockKind.FOCUS ? Phase.FOCUS : Phase.BREAK;
    }

    public String phaseLabel() {
        return switch (phase()) {
            case DONE -> "Done for today";
            case FOCUS -> timer.state() == State.PAUSED ? "Focus · paused" : "Focus";
            case BREAK -> timer.state() == State.PAUSED ? "Break · paused" : "Break";
        };
    }

    public String sessionLabel(Plan plan) {
        Block b = shown();
        if (b == null) {
            return store.completed() + " of " + plan.placed() + " sessions";
        }
        return b.kind() == BlockKind.FOCUS ? "Session " + b.session() + " of " + plan.placed()
                : "After session " + b.session();
    }

    public String timeText() {
        int s = timer.remainingSeconds();
        return "%02d:%02d".formatted(s / 60, s % 60);
    }

    /** "until 09:15" while the block runs, the clock time it ends at; null otherwise (paused, idle, prompt). */
    public String untilText() {
        if (timer.state() != State.RUNNING) {
            return null;
        }
        return "until " + Minutes.format((clock.secondOfDay() + timer.remainingSeconds() + 59) / 60);
    }

    /** The line under the time: the topic or the block's length, and while it runs, when it ends. */
    public String ringSub() {
        String until = untilText();
        return until == null ? ringLabel() : ringLabel() + "\n" + until;
    }

    private String ringLabel() {
        Block b = shown();
        if (b == null) {
            return "All blocks complete";
        }
        if (b.kind() == BlockKind.FOCUS && !topic(b.session()).isBlank()) {
            return topic(b.session()).trim();
        }
        int minutes = (timer.totalSeconds() + 59) / 60;
        return minutes + " min " + (b.kind() == BlockKind.FOCUS ? "focus" : "break");
    }

    public String toggleLabel() {
        if (timer.isDayOver()) {
            return "Start over";
        }
        return switch (timer.state()) {
            case RUNNING -> "Pause";
            case PAUSED -> "Resume";
            case IDLE, PROMPT -> waiting() ? "Starts at " + Minutes.format(timer.next().start()) : "Start";
        };
    }

    /** True while a fixed block is in the way: the next block cannot start until its planned time. */
    public boolean waiting() {
        return timer.secondsUntilNext() > 0;
    }

    public boolean running() {
        return timer.state() == State.RUNNING;
    }

    /** Start, pause, resume or start over, whichever the main button says. */
    public void toggle() {
        if (timer.isDayOver()) {
            forgetCelebrations();
            timer.startOver();
            return;
        }
        switch (timer.state()) {
            case RUNNING -> timer.pause();
            case PAUSED -> timer.resume();
            case IDLE, PROMPT -> timer.start();
        }
    }

    public void reset() {
        if (timer.isDayOver()) {
            forgetCelebrations();
            timer.startOver();
        } else {
            timer.reset();
        }
    }

    public void skip() {
        timer.skip();
    }

    /** Ends the running block now and counts it; the break prompt opens. */
    public void finishEarly() {
        timer.finishEarly();
    }

    /** The line for the block after the one on show, or null when nothing is left at all. */
    public String upNext() {
        List<Block> up = timer.upcoming();
        boolean showingNext = timer.state() == State.IDLE || timer.state() == State.PROMPT;
        int index = showingNext ? 1 : 0;
        if (up.isEmpty()) {
            return null;
        }
        if (index >= up.size()) {
            return "Last block of the day";
        }
        Block n = up.get(index);
        return "Up next · " + (n.kind() == BlockKind.FOCUS ? "Session " + n.session() : n.duration() + " min break")
                + " at " + Minutes.format(n.start());
    }

    /** The fixed block (meal, gym, event, leisure) that starts next, if it has not started yet; else null. */
    public Block fixedAhead() {
        return timer.plan().blocks().stream()
                .filter(b -> !b.kind().isTimed() && b.kind() != BlockKind.WAKE && b.start() * 60 >= clock.secondOfDay())
                .min(java.util.Comparator.comparingInt(Block::start)).orElse(null);
    }

    /** What the break prompt should say, or null when it should not show. Adds the warning about a fixed block ahead. */
    public Prompt prompt() {
        Prompt p = basePrompt();
        Block fixed = p == null ? null : fixedAhead();
        int free = fixed == null ? -1 : (fixed.start() * 60 - clock.secondOfDay()) / 60;
        if (fixed == null || free > EXTEND_WARNING_WINDOW) {
            return p;
        }
        String note = fixed.title() + " starts at " + Minutes.format(fixed.start()) + ", " + free
                + " min from now. Adding more than that runs into it.";
        return new Prompt(p.title(), p.message(), p.startLabel(), p.extendWhat(), p.startDisabled(), note, free);
    }

    /** A fixed block further ahead than this is not worth a warning about extending. */
    private static final int EXTEND_WARNING_WINDOW = 60;

    private Prompt basePrompt() {
        if (timer.state() != State.PROMPT) {
            return null;
        }
        Block ended = timer.current();
        Block next = timer.next();
        boolean focusEnded = ended.kind() == BlockKind.FOCUS;
        String extend = focusEnded ? "session" : "break";
        if (next == null) {
            return new Prompt(focusEnded ? "Session " + ended.session() + " done" : "Break over",
                    "That was the last block of the day.", null, extend);
        }
        Block fixed = timer.waitingFor();
        if (fixed != null) {
            String what = next.kind() == BlockKind.FOCUS ? "Session " + next.session()
                    : "The " + next.duration() + " min break";
            return new Prompt(focusEnded ? "Session " + ended.session() + " done" : "Break over",
                    fixed.title() + " is " + Minutes.format(fixed.start()) + " to " + Minutes.format(fixed.end())
                            + (focusEnded ? ", so no break is needed. " : ". ") + what + " starts at "
                            + Minutes.format(next.start()) + ".",
                    "Starts at " + Minutes.format(next.start()), extend, true);
        }
        if (next.kind() == BlockKind.FOCUS) {
            return new Prompt(focusEnded ? "Session " + ended.session() + " done" : "Break over",
                    "Ready for session " + next.session() + "?", "Start session", extend);
        }
        return new Prompt("Break time", "Session " + ended.session() + " is done. A " + next.duration()
                + " min break is next.", "Start break", extend);
    }

    // ---- today ----------------------------------------------------------------------------

    public int coreDone() {
        return store.completedCore();
    }

    public String ofLabel(Plan plan) {
        return "of " + plan.coreSessions() + " core sessions";
    }

    public boolean showStretch(Plan plan) {
        return plan.stretchSessions() > 0;
    }

    public String stretchLabel(Plan plan) {
        return "Stretch: " + store.completedStretch() + " of " + plan.stretchSessions();
    }

    public boolean goalReached(Plan plan) {
        return plan.coreSessions() > 0 && coreDone() >= plan.coreSessions();
    }

    public String focusTimeText() {
        int minutes = store.focusSeconds() / 60;
        return (minutes / 60) + " h " + "%02d".formatted(minutes % 60) + " min";
    }

    public String pipsLabel(Plan plan) {
        return store.completed() + " of " + plan.placed() + " sessions complete";
    }

    /** One dot per planned session: done (filled), running (outlined) or still to come. */
    public List<Pip> pips(Plan plan) {
        Set<Integer> done = new HashSet<>();
        for (CompletedSession s : store.sessions()) {
            done.add(s.session());
        }
        Block cur = timer.current();
        boolean running = (timer.state() == State.RUNNING || timer.state() == State.PAUSED)
                && cur != null && cur.kind() == BlockKind.FOCUS;
        List<Pip> pips = new ArrayList<>();
        for (int i = 1; i <= plan.placed(); i++) {
            pips.add(new Pip(done.contains(i), running && cur.session() == i, i > plan.coreTarget()));
        }
        return pips;
    }
}
