package pomodoro.timer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import pomodoro.core.Block;
import pomodoro.core.BlockKind;
import pomodoro.core.DayAdjustments;
import pomodoro.core.DayConfig;
import pomodoro.core.Minutes;
import pomodoro.core.Planner;
import pomodoro.session.InMemorySessionStore;
import pomodoro.timer.PomodoroTimer.State;
import pomodoro.timer.PomodoroTimer.Status;

class PomodoroTimerTest {

    private static final DayConfig CFG = pomodoro.core.SpecDay.config();
    private static final DayAdjustments ADJ = DayAdjustments.defaults(CFG);

    // the spec's example day: S1 starts 08:25 and the day runs exactly as planned
    private final ManualTimeSource clock = new ManualTimeSource("08:25");
    private final InMemorySessionStore store = new InMemorySessionStore();
    private final PomodoroTimer timer = new PomodoroTimer(CFG, ADJ, clock, store);

    private static int t(String hhmm) {
        return Minutes.parse(hhmm);
    }

    /** Starts the next block and lets its full time run out. */
    private void runNextToTheEnd() {
        Block next = timer.next();
        clock.atLeast(next.start());
        timer.start();
        clock.advanceSeconds(timer.remainingSeconds());
        timer.tick();
    }

    // ---- starting and finishing a block --------------------------------------------------

    @Test
    void startsIdleWithTheFirstSessionNext() {
        assertEquals(State.IDLE, timer.state());
        assertEquals(1, timer.next().session());
        assertEquals(BlockKind.FOCUS, timer.next().kind());
        assertEquals(50 * 60, timer.remainingSeconds());
    }

    @Test
    void startingOnTimeLeavesThePlanAsPlanned() {
        List<Block> planned = Planner.plan(CFG, ADJ, List.of(), 0).blocks();

        timer.start();

        assertEquals(State.RUNNING, timer.state());
        assertEquals(planned, timer.plan().blocks());
    }

    @Test
    void runningOutCountsTheSessionAndOpensThePrompt() {
        timer.start();
        clock.advanceMinutes(50);
        timer.tick();

        assertEquals(State.PROMPT, timer.state());
        assertEquals(1, store.completed());
        assertEquals(1, timer.current().session());
        assertEquals(Status.DONE, timer.status(timer.current()));
        assertEquals(BlockKind.BREAK, timer.next().kind());
    }

    @Test
    void breaksAreNotCountedAsSessions() {
        timer.start();
        clock.advanceMinutes(50);
        timer.tick();
        timer.start();                     // the break
        clock.advanceMinutes(10);
        timer.tick();

        assertEquals(State.PROMPT, timer.state());
        assertEquals(1, store.completed());
    }

    @Test
    void doesNothingBeforeTheTimeIsUp() {
        timer.start();
        clock.advanceSeconds(50 * 60 - 1);
        timer.tick();

        assertEquals(State.RUNNING, timer.state());
        assertEquals(1, timer.remainingSeconds());
        assertEquals(0, store.completed());
    }

    // ---- adding time ---------------------------------------------------------------------

    @Test
    void extraTimeOnThePromptRunsAgainButCountsTheSessionOnlyOnce() {
        timer.start();
        clock.advanceMinutes(50);
        timer.tick();

        timer.extend(5);
        assertEquals(State.RUNNING, timer.state());
        assertEquals(5 * 60, timer.remainingSeconds());

        clock.advanceMinutes(5);
        timer.tick();

        assertEquals(State.PROMPT, timer.state());
        assertEquals(1, store.completed());
        assertEquals(55 * 60, store.sessions().getFirst().focusSeconds());
    }

    @Test
    void addingTimeWhileRunningMovesTheEndLater() {
        timer.start();
        clock.advanceMinutes(10);
        timer.extend(10);

        assertEquals(50 * 60, timer.remainingSeconds());
        clock.advanceMinutes(49);
        timer.tick();
        assertEquals(State.RUNNING, timer.state());
    }

    @Test
    void extraTimeDelaysEverythingAfterIt_butNotTheFixedBlocks() {
        List<Block> original = Planner.plan(CFG, ADJ, List.of(), 0).queue();
        timer.start();
        clock.advanceMinutes(50);
        timer.tick();

        timer.extend(10);

        List<Block> queue = timer.plan().queue();
        assertEquals(original.get(2).start() + 10, queue.get(2).start());   // session 2: 09:25 -> 09:35
        assertTrue(timer.plan().blocks().stream()
                .anyMatch(b -> b.title().equals("Lunch") && b.start() == t("12:30")));
    }

    @Test
    void sittingOnThePromptDelaysTheNextBlock() {
        timer.start();
        clock.advanceMinutes(50);
        timer.tick();
        assertEquals(t("09:15"), timer.next().start());

        clock.advanceMinutes(5);

        assertEquals(t("09:20"), timer.next().start());
        timer.start();                      // the break starts 5 minutes late
        assertEquals(t("09:30"), timer.plan().queue().get(2).start());   // so session 2 does too
    }

    @Test
    void waitingOnThePromptIsNotFocusTime() {
        timer.start();
        clock.advanceMinutes(50);
        timer.tick();
        clock.advanceMinutes(3);            // thinking about it

        timer.extend(5);
        clock.advanceMinutes(5);
        timer.tick();

        assertEquals(55 * 60, store.sessions().getFirst().focusSeconds());
    }

    @Test
    void extendingDoesNothingWhenIdle() {
        timer.extend(5);

        assertEquals(State.IDLE, timer.state());
    }

    // ---- pause, skip, reset --------------------------------------------------------------

    @Test
    void pausedTimeIsNotFocusTime() {
        timer.start();
        clock.advanceMinutes(10);
        timer.pause();
        clock.advanceMinutes(20);
        assertEquals(State.PAUSED, timer.state());
        assertEquals(40 * 60, timer.remainingSeconds());

        timer.resume();
        clock.advanceMinutes(40);
        timer.tick();

        assertEquals(State.PROMPT, timer.state());
        assertEquals(50 * 60, store.sessions().getFirst().focusSeconds());
    }

    @Test
    void skippingARunningSessionDoesNotCountIt() {
        timer.start();
        clock.advanceMinutes(10);

        timer.skip();

        assertEquals(State.IDLE, timer.state());
        assertEquals(0, store.completed());
        assertEquals(Status.SKIPPED, timer.status(timer.plan().queue().getFirst()));
    }

    @Test
    void skippingASessionOwesNoBreakSoTheNextSessionStartsNow() {
        timer.start();
        clock.advanceMinutes(5);
        timer.skip();

        Block next = timer.next();
        assertEquals(BlockKind.FOCUS, next.kind());
        assertEquals(2, next.session());
        assertEquals(t("08:30"), next.start());     // right now, not after a break
    }

    @Test
    void skippingOnThePromptSkipsTheBreak() {
        timer.start();
        clock.advanceMinutes(50);
        timer.tick();

        timer.skip();

        assertEquals(State.IDLE, timer.state());
        assertEquals(2, timer.next().session());
        assertEquals(BlockKind.FOCUS, timer.next().kind());
        assertEquals(1, store.completed());
    }

    @Test
    void resetOnlyRestartsTheCurrentBlock() {
        timer.start();
        clock.advanceMinutes(1);

        timer.reset();

        assertEquals(State.IDLE, timer.state());
        assertEquals(0, store.completed());
        assertEquals(1, timer.next().session());
        timer.start();
        assertEquals(50 * 60, timer.remainingSeconds());
    }

    // ---- a whole day ---------------------------------------------------------------------

    @Test
    void runningTheWholeDayOnTimeReproducesThePlanAndCountsEverySession() {
        List<Block> planned = Planner.plan(CFG, ADJ, List.of(), 0).blocks();

        while (timer.next() != null) {
            runNextToTheEnd();
        }

        assertTrue(timer.isDayOver());
        assertEquals(8, store.completed());
        assertEquals(6, store.completedCore());
        assertEquals(2, store.completedStretch());
        assertEquals(java.util.Collections.nCopies(8, 50 * 60),
                store.sessions().stream().map(s -> s.focusSeconds()).toList());
        assertEquals(planned, timer.plan().blocks());
        assertTrue(timer.plan().queue().stream().allMatch(b -> timer.status(b) == Status.DONE));
    }

    @Test
    void startOverForgetsTheDay() {
        runNextToTheEnd();
        runNextToTheEnd();

        timer.startOver();

        assertEquals(State.IDLE, timer.state());
        assertEquals(0, store.completed());
        assertEquals(1, timer.next().session());
        assertEquals(Status.TODO, timer.status(timer.next()));
    }

    // ---- robustness ----------------------------------------------------------------------

    @Test
    void callsThatDoNotApplyAreIgnored() {
        timer.pause();
        timer.resume();
        timer.tick();
        timer.reset();
        timer.start();
        timer.start();                      // already running

        assertEquals(State.RUNNING, timer.state());
        assertEquals(50 * 60, timer.remainingSeconds());
    }

    @Test
    void aSleepingLaptopStillEndsTheBlockWhereItWasDue() {
        timer.start();
        clock.advanceMinutes(120);          // asleep far past the end
        timer.tick();

        assertEquals(State.PROMPT, timer.state());
        assertEquals(50 * 60, store.sessions().getFirst().focusSeconds());
        assertEquals(t("10:25"), timer.next().start());   // the break could only start now
    }

    @Test
    void listenersHearAboutEveryChange() {
        AtomicInteger calls = new AtomicInteger();
        timer.addListener(calls::incrementAndGet);

        timer.start();
        clock.advanceMinutes(50);
        timer.tick();
        timer.skip();

        assertEquals(3, calls.get());
        assertNotNull(timer.next());
        assertNull(timer.current());
    }
}
