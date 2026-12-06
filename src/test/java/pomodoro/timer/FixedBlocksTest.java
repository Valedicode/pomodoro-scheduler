package pomodoro.timer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import pomodoro.core.DayConfig;
import pomodoro.core.Minutes;
import pomodoro.session.InMemorySessionStore;
import pomodoro.timer.PomodoroTimer.State;
import pomodoro.timer.PomodoroTimer.Status;
import pomodoro.ui.DayState;

/** The timer follows the clock where it matters: a session never starts on top of a meal (lunch is 12:30 to 13:30). */
class FixedBlocksTest {
    private static final DayConfig CFG = DayConfig.defaults();

    private ManualTimeSource clock;
    private DayState day;
    private PomodoroTimer timer;

    private void openAt(String hhmm) {
        clock = new ManualTimeSource(hhmm);
        day = new DayState(CFG, clock, new InMemorySessionStore());
        timer = day.timer();
    }

    private void runOut() {
        clock.advanceSeconds(timer.remainingSeconds());
        timer.tick();
    }

    @Test
    void aSessionThatEndsAtLunchIsNotFollowedByOneOnTopOfIt() {
        openAt("11:40");
        timer.start();
        runOut();                                              // 11:40-12:30, lunch starts right now

        assertEquals(State.PROMPT, timer.state());
        assertEquals("Lunch", timer.waitingFor().title());
        assertEquals(Minutes.parse("13:40"), timer.next().start());

        timer.start();                                         // pressed anyway: nothing happens
        assertEquals(State.PROMPT, timer.state());
        assertTrue(day.waiting());
        assertEquals("Starts at 13:40", day.toggleLabel());
        assertTrue(day.prompt().startDisabled());
        assertTrue(day.prompt().message().contains("Lunch is 12:30 to 13:30, so no break is needed"),
                day.prompt().message());
        assertTrue(day.prompt().message().contains("Session 2 starts at 13:40"), day.prompt().message());
    }

    @Test
    void itStartsAgainWhenTheMealIsOver() {
        openAt("11:40");
        timer.start();
        runOut();

        clock.atLeast(Minutes.parse("13:40"));

        assertEquals(0, timer.secondsUntilNext());
        assertNull(timer.waitingFor());
        assertEquals("Start session", day.prompt().startLabel());
        timer.start();
        assertEquals(State.RUNNING, timer.state());
        assertEquals(2, timer.current().session());
    }

    @Test
    void noBreakIsOfferedRightBeforeAMeal() {
        openAt("11:25");
        timer.start();
        runOut();                                              // ends 12:15, lunch at 12:30 is the rest, so no break

        assertTrue(day.waiting());
        assertEquals("Starts at 13:40", day.toggleLabel());
    }

    @Test
    void skippingWhileWaitingDropsTheNextSessionAndDoesNotRunThroughLunch() {
        openAt("11:40");
        timer.start();
        runOut();

        timer.skip();                                          // drops session 2 (it was waiting for lunch to end)

        assertEquals(State.IDLE, timer.state());
        assertEquals(Status.SKIPPED, timer.status(timer.plan().queue().stream()
                .filter(b -> b.session() == 2).findFirst().orElseThrow()));
        assertNotNull(timer.next());
        assertTrue(timer.next().start() >= Minutes.parse("13:30"), "next starts at " + timer.next().start());
    }

    // ---- finishing early -----------------------------------------------------------------

    @Test
    void finishingEarlyCountsTheSessionAndOpensTheBreakPrompt() {
        openAt("09:00");
        timer.start();
        clock.advanceMinutes(20);

        timer.finishEarly();

        assertEquals(State.PROMPT, timer.state());
        assertEquals(1, day.coreDone());
        assertEquals(20 * 60, timer.store().sessions().getFirst().focusSeconds());
        assertEquals("Start break", day.prompt().startLabel());
        assertEquals(Minutes.parse("09:20"), timer.next().start());   // the break starts now
    }

    @Test
    void aPausedBlockEndsAtTheMomentOfThePause() {
        openAt("09:00");
        timer.start();
        clock.advanceMinutes(20);
        timer.pause();
        clock.advanceMinutes(30);                              // away from the desk

        timer.finishEarly();

        assertEquals(State.PROMPT, timer.state());
        assertEquals(20 * 60, timer.store().sessions().getFirst().focusSeconds());   // the 30 min away are not counted
    }

    @Test
    void finishingEarlyWithNothingRunningDoesNothing() {
        openAt("09:00");

        timer.finishEarly();

        assertEquals(State.IDLE, timer.state());
        assertEquals(0, day.coreDone());
    }

    @Test
    void addingTimeThatRunsIntoTheMealIsWarnedAbout() {
        openAt("11:25");
        timer.start();
        runOut();                                              // ends 12:15, lunch is at 12:30: 15 minutes free

        DayState.Prompt p = day.prompt();

        assertEquals(15, p.extendFree());
        assertTrue(p.extendNote().contains("Lunch starts at 12:30"), p.extendNote());
        assertTrue(!p.runsInto(10));
        assertTrue(p.runsInto(20));
    }

    @Test
    void noWarningWhenNothingFixedIsNear() {
        openAt("08:25");
        timer.start();
        runOut();                                              // ends 09:15, lunch is over three hours away

        assertNull(day.prompt().extendNote());
        assertTrue(!day.prompt().runsInto(60));
    }
}
