package pomodoro.timer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import pomodoro.core.Block;
import pomodoro.core.BlockKind;
import pomodoro.core.DayAdjustments;
import pomodoro.core.DayConfig;
import pomodoro.core.Plan;
import pomodoro.core.Planner;
import pomodoro.session.CompletedSession;
import pomodoro.session.SessionStore;

/**
 * Walks the day's focus and break blocks one at a time. No JavaFX, no threads: the UI calls
 * {@link #tick()} often (a few times a second) and reads the state after each listener callback.
 *
 * <p>The timer stores when a block <em>ends</em> instead of counting seconds down, so it does not
 * drift and is right again after the laptop sleeps.
 *
 * <p>States: {@code IDLE} (the next block waits for {@link #start()}), {@code RUNNING},
 * {@code PAUSED}, and {@code PROMPT}, entered when a block runs out. In {@code PROMPT} the user
 * chooses {@link #start()} for the next block or {@link #extend(int)} to add minutes to the block
 * that just ended. A focus session is counted in the store when it runs out, once, however often
 * it is extended afterwards.
 *
 * <p>Every block starts when the user starts it, so extra minutes and time spent on the prompt
 * delay the rest of the day: the plan is laid out again after the blocks already started.
 */
public final class PomodoroTimer {

    public enum State { IDLE, RUNNING, PAUSED, PROMPT }

    public enum Status { TODO, ACTIVE, DONE, SKIPPED }

    private DayConfig config;
    private final TimeSource time;
    private final SessionStore store;
    private final List<Runnable> listeners = new ArrayList<>();
    private final List<Block> done = new ArrayList<>();
    private final Map<String, Status> status = new HashMap<>();
    private DayAdjustments adjustments;

    private State state = State.IDLE;

    // the running (or paused) block; times are seconds since midnight
    private Block running;
    private int runStart;
    private int runEnd;
    private int pausedTotal;
    private int pausedAt;
    private int pausedRemaining;

    // the block that just ran out, while in PROMPT
    private Block ended;
    private int endedStart;
    private int endedEnd;
    private int endedPaused;

    public PomodoroTimer(DayConfig config, DayAdjustments adjustments, TimeSource time, SessionStore store) {
        this.config = config;
        this.adjustments = adjustments;
        this.time = time;
        this.store = store;
    }

    // ---- reading -------------------------------------------------------------------------

    public State state() {
        return state;
    }

    public SessionStore store() {
        return store;
    }

    /** The plan for the whole day: blocks already started as they happened, the rest laid out after them. */
    public Plan plan() {
        return Planner.plan(config, adjustments, committed(), skippedKeys(), now() / 60);
    }

    /** The block that is running or paused, or the one that just ran out in PROMPT; otherwise null. */
    public Block current() {
        return state == State.PROMPT ? ended : running;
    }

    /** The blocks not started yet, in order. */
    public List<Block> upcoming() {
        List<Block> queue = plan().queue();
        int started = Math.min(done.size() + (running != null ? 1 : 0), queue.size());
        return queue.subList(started, queue.size());
    }

    /** The block that starts next, or null when the day is over. */
    public Block next() {
        List<Block> upcoming = upcoming();
        return upcoming.isEmpty() ? null : upcoming.getFirst();
    }

    /**
     * Seconds until the next block may start: more than zero when the plan has it later than now,
     * because a meal, the gym or an event is in the way. Zero when it can start right now.
     */
    public int secondsUntilNext() {
        Block next = next();
        if (next == null || (state != State.IDLE && state != State.PROMPT)) {
            return 0;
        }
        return Math.max(0, next.start() * 60 - now());
    }

    /** The fixed block (meal, gym, event) the next block has to wait for, or null when it need not wait for one. */
    public Block waitingFor() {
        Block next = next();
        if (secondsUntilNext() == 0 || next == null) {
            return null;
        }
        int nowMinute = now() / 60;
        return plan().blocks().stream()
                .filter(b -> !b.kind().isTimed() && b.kind() != BlockKind.WAKE)
                .filter(b -> b.start() < next.start() && b.end() > nowMinute)
                .findFirst().orElse(null);
    }

    public boolean isDayOver() {
        return (state == State.IDLE || state == State.PROMPT) && next() == null;
    }

    public Status status(Block block) {
        return status.getOrDefault(block.key(), Status.TODO);
    }

    /** Seconds left in the running block; the length of the next block when nothing is running. */
    public int remainingSeconds() {
        return switch (state) {
            case RUNNING -> Math.max(0, runEnd - now());
            case PAUSED -> pausedRemaining;
            case IDLE, PROMPT -> {
                Block next = next();
                yield next == null ? 0 : next.duration() * 60;
            }
        };
    }

    /** Length of the running block, including time added to it; for drawing the progress ring. */
    public int totalSeconds() {
        return switch (state) {
            case RUNNING -> runEnd - runStart - pausedTotal;
            case PAUSED -> pausedAt - runStart - pausedTotal + pausedRemaining;
            case IDLE, PROMPT -> remainingSeconds();
        };
    }

    /** How far the running block has come, from 0 to 1; 0 when nothing is running. */
    public double progress() {
        if (running == null) {
            return 0;
        }
        int total = totalSeconds();
        return total <= 0 ? 1 : Math.min(1, Math.max(0, 1 - (double) remainingSeconds() / total));
    }

    /**
     * Swaps in a changed setup without losing the day: blocks already started keep their real times,
     * sessions done stay counted, and everything still to come is laid out again with the new setup.
     */
    public void setConfig(DayConfig config) {
        this.config = config;
        changed();
    }

    public void setAdjustments(DayAdjustments adjustments) {
        this.adjustments = adjustments;
        changed();
    }

    public void addListener(Runnable listener) {
        listeners.add(listener);
    }

    // ---- acting --------------------------------------------------------------------------

    /** Starts the next block now. Only from IDLE or PROMPT; ignored otherwise. */
    public void start() {
        if ((state != State.IDLE && state != State.PROMPT) || secondsUntilNext() > 0) {
            return;                                   // not startable, or a fixed block is in the way
        }
        Block next = next();
        if (next == null) {
            return;
        }
        int now = now();
        running = next;
        runStart = now;
        runEnd = now + next.duration() * 60;
        pausedTotal = 0;
        ended = null;
        state = State.RUNNING;
        status.put(next.key(), Status.ACTIVE);
        changed();
    }

    public void pause() {
        if (state != State.RUNNING) {
            return;
        }
        pausedAt = now();
        pausedRemaining = Math.max(0, runEnd - pausedAt);
        state = State.PAUSED;
        changed();
    }

    public void resume() {
        if (state != State.PAUSED) {
            return;
        }
        int now = now();
        pausedTotal += now - pausedAt;
        runEnd = now + pausedRemaining;
        state = State.RUNNING;
        changed();
    }

    /**
     * Adds minutes to the current block. While running or paused it moves the end later. In PROMPT it
     * takes the block that just ran out up again for the extra minutes, counted from now.
     */
    public void extend(int minutes) {
        if (minutes <= 0) {
            return;
        }
        switch (state) {
            case RUNNING -> runEnd += minutes * 60;
            case PAUSED -> pausedRemaining += minutes * 60;
            case PROMPT -> {
                int now = now();
                done.removeLast();
                running = ended;
                runStart = endedStart;
                pausedTotal = endedPaused + (now - endedEnd);   // waiting on the prompt is not focus time
                runEnd = now + minutes * 60;
                ended = null;
                state = State.RUNNING;
                status.put(running.key(), Status.ACTIVE);
            }
            case IDLE -> {
                return;
            }
        }
        changed();
    }

    /**
     * Ends the running or paused block now and counts it, as if its time had run out: the break
     * prompt opens. For a session that is done sooner than planned; use {@link #skip()} to drop one.
     */
    public void finishEarly() {
        if (running == null) {
            return;
        }
        runEnd = state == State.PAUSED ? pausedAt : now();
        finishRunning();
    }

    /**
     * Skips a block without counting it. While running or paused that is the current block; in IDLE
     * or PROMPT it is the next one (after a focus session: the break).
     */
    public void skip() {
        int now = now();
        if (running != null) {
            done.add(span(running, runStart / 60, Math.max(runStart / 60, now / 60)));
            status.put(running.key(), Status.SKIPPED);
            running = null;
        } else {
            Block next = next();
            if (next == null) {
                return;
            }
            done.add(span(next, now / 60, now / 60));
            status.put(next.key(), Status.SKIPPED);
        }
        ended = null;
        state = State.IDLE;
        changed();
    }

    /** Throws the running block away so it can be started again from the top. Nothing is counted. */
    public void reset() {
        if (running == null) {
            return;
        }
        status.remove(running.key());
        running = null;
        state = State.IDLE;
        changed();
    }

    /** Forgets the whole day's progress, including the session count. */
    public void startOver() {
        done.clear();
        status.clear();
        running = null;
        ended = null;
        state = State.IDLE;
        store.clear();
        changed();
    }

    /** Call often. Ends the running block when its time is up. */
    public void tick() {
        if (state == State.RUNNING && now() >= runEnd) {
            finishRunning();
        }
    }

    // ---- internals -----------------------------------------------------------------------

    private void finishRunning() {
        Block block = span(running, runStart / 60, Math.max(runStart / 60, runEnd / 60));
        done.add(block);
        status.put(block.key(), Status.DONE);
        ended = block;
        endedStart = runStart;
        endedEnd = runEnd;
        endedPaused = pausedTotal;
        running = null;
        state = State.PROMPT;
        if (block.kind() == BlockKind.FOCUS) {
            store.record(new CompletedSession(block.session(), block.stretch(), block.shortened(),
                    endedStart, endedEnd, endedEnd - endedStart - endedPaused));
        }
        changed();
    }

    private java.util.Set<String> skippedKeys() {
        java.util.Set<String> keys = new java.util.HashSet<>();
        status.forEach((key, s) -> {
            if (s == Status.SKIPPED) {
                keys.add(key);
            }
        });
        return keys;
    }

    /** The blocks already started, plus the running one projected to its end. */
    private List<Block> committed() {
        List<Block> list = new ArrayList<>(done);
        if (running != null) {
            int endSecond = state == State.PAUSED ? now() + pausedRemaining : runEnd;
            int startMinute = runStart / 60;
            list.add(span(running, startMinute, Math.max(startMinute, (endSecond + 59) / 60)));
        }
        return list;
    }

    private static Block span(Block b, int start, int end) {
        return new Block(b.kind(), b.title(), start, end, b.session(), b.stretch(), b.peak(), b.shortened());
    }

    private int now() {
        return time.secondOfDay();
    }

    private void changed() {
        for (Runnable listener : List.copyOf(listeners)) {
            listener.run();
        }
    }
}
