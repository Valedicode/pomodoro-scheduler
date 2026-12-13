package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import pomodoro.core.BlockKind;
import pomodoro.core.DayConfig;
import pomodoro.core.DayType;
import pomodoro.core.FixedEvent;
import pomodoro.core.Minutes;
import pomodoro.core.Plan;
import pomodoro.session.InMemorySessionStore;
import pomodoro.timer.PomodoroTimer.State;
import pomodoro.timer.TimeSource;

class DayStateTest {

    private int seconds = Minutes.parse("08:25") * 60;
    private final TimeSource clock = () -> seconds;
    private final InMemorySessionStore store = new InMemorySessionStore();
    private final DayState day = new DayState(pomodoro.core.SpecDay.config(), clock, store);

    private void advanceMinutes(int m) {
        seconds += m * 60;
    }

    /** Starts the next block and lets it run out. */
    private void finishNextBlock() {
        day.timer().start();
        advanceMinutes(day.timer().remainingSeconds() / 60);
        day.timer().tick();
    }

    // ---- adjusting the day ---------------------------------------------------------------

    @Test
    void theDefaultDayIsTheSpecExample() {
        Plan plan = day.timer().plan();

        assertEquals("8 sessions planned · 6 core + 2 stretch · 50 min focus, 10 min break",
                day.planSummary(plan));
        assertNull(day.planWarning(plan));
        assertEquals("6 core sessions plus 2 stretch.", day.dayHint());
    }

    @Test
    void aLighterDayChangesThePlanAndTheHint() {
        day.setDayType(DayType.LIGHT);
        Plan plan = day.timer().plan();

        assertEquals(4, plan.placed());
        assertEquals("4 core sessions, no stretch. A longer free evening.", day.dayHint());
        day.setDayType(DayType.OFF);
        assertEquals("2 core sessions, then the day is yours.", day.dayHint());
    }

    @Test
    void pushingBackStopsAtThreeHoursAndCanBeUndone() {
        for (int i = 0; i < 10; i++) {
            day.pushBack();
        }
        assertEquals(DayState.MAX_PUSH, day.adjustments().lateMinutes());
        assertTrue(day.lateHint().startsWith("Day pushed back 180 min."));

        day.undoPush();
        assertEquals(0, day.adjustments().lateMinutes());
        assertTrue(day.lateHint().startsWith("Pushes the day back."));
    }

    @Test
    void droppingStretchLeavesOnlyCoreSessions() {
        day.toggleDropStretch();

        assertEquals(6, day.timer().plan().placed());
        day.toggleDropStretch();
        assertEquals(8, day.timer().plan().placed());
    }

    @Test
    void aMealCanBeSkippedAndBroughtBack() {
        day.toggleMeal("lu");
        assertTrue(day.mealChips().get(1).skipped());
        assertEquals("Lunch skipped", day.mealChips().get(1).label());
        assertTrue(day.timer().plan().blocks().stream().noneMatch(b -> b.title().equals("Lunch")));

        day.toggleMeal("lu");
        assertFalse(day.mealChips().get(1).skipped());
        assertEquals("Skip lunch", day.mealChips().get(1).label());
    }

    @Test
    void startingLaterLeavesOutMealsThatAreOverAndTheyCannotBeSwitchedBack() {
        day.setStart(Minutes.parse("14:00"));

        DayState.MealChip breakfast = day.mealChips().getFirst();
        assertTrue(breakfast.auto());
        assertEquals("Breakfast already over", breakfast.label());
        assertTrue(day.mealChips().get(1).auto());                 // lunch too
        assertFalse(day.mealChips().get(2).auto());                // dinner is still ahead
        assertEquals("Already over, so left out: breakfast and lunch.", day.startHint());

        day.toggleMeal("bf");
        assertTrue(day.mealChips().getFirst().auto());
    }

    @Test
    void theDayStartsAtTheTimeItIsNowAndLeavesOutBreakfastThatIsOver() {
        assertEquals(Minutes.parse("08:25"), day.start());
        assertEquals("Already over, so left out: breakfast.", day.startHint());   // 07:45-08:15 is behind us
        assertEquals(Minutes.parse("08:25"), day.timer().plan().queue().getFirst().start());
    }

    @Test
    void theChimeRunsOnceWhenABlockEndsAndNotWhenSoundIsOff() {
        int[] chimes = {0};
        day.setOnBlockEnd(() -> chimes[0]++);

        finishNextBlock();
        assertEquals(1, chimes[0]);

        day.timer().start();                       // the break starts, no new chime
        assertEquals(1, chimes[0]);

        day.setSoundEnabled(false);
        advanceMinutes(10);
        day.timer().tick();                        // the break ends, but sound is off
        assertEquals(1, chimes[0]);
    }

    @Test
    void oneOffEventsFlowIntoThePlanAndCanBeRemoved() {
        day.addEvent("  Dinner out ", Minutes.parse("19:40"), 50);

        assertEquals(1, day.adjustments().events().size());
        assertEquals("Dinner out", day.adjustments().events().getFirst().name());
        assertTrue(day.timer().plan().blocks().stream().anyMatch(b -> b.kind() == BlockKind.EVENT));
        assertEquals(7, day.timer().plan().placed());

        day.removeEvent(day.adjustments().events().getFirst().id());
        assertEquals(8, day.timer().plan().placed());
    }

    @Test
    void eventLengthAndEndAreKeptSensible() {
        day.addEvent("", Minutes.parse("23:50"), 1000);

        var event = day.adjustments().events().getFirst();
        assertEquals("Event", event.name());
        assertTrue(event.end() <= 24 * 60);
        assertTrue(event.end() - event.start() >= 15);
    }

    @Test
    void warnsWhenTheCoreGoalDoesNotFit() {
        day.addEvent("Exam", Minutes.parse("13:40"), 360);
        Plan plan = day.timer().plan();

        assertEquals("Only 5 of 6 core sessions fit today. Try a lighter day type or move an event.",
                day.planWarning(plan));
    }

    // ---- the timer card ------------------------------------------------------------------

    @Test
    void beforeStartingItOffersTheFirstSession() {
        Plan plan = day.timer().plan();

        assertEquals(DayState.Phase.FOCUS, day.phase());
        assertEquals("Focus", day.phaseLabel());
        assertEquals("Session 1 of 8", day.sessionLabel(plan));
        assertEquals("50:00", day.timeText());
        assertEquals("50 min focus", day.ringSub());
        assertEquals("Start", day.toggleLabel());
        assertEquals("Up next · 10 min break at 09:15", day.upNext());
    }

    @Test
    void whileRunningTheClockTimeItEndsAtShowsUnderTheCountdown() {
        assertNull(day.untilText());                              // not started: no end time yet

        day.toggle();
        assertEquals("until 09:15", day.untilText());             // started 08:25, 50 min
        assertEquals("50 min focus\nuntil 09:15", day.ringSub());

        day.toggle();                                             // paused: the end moves, so none is shown
        assertNull(day.untilText());
        assertEquals("50 min focus", day.ringSub());
    }

    @Test
    void aTopicReplacesTheDurationUnderTheTime() {
        day.setTopic(1, "  Linear algebra ");

        assertEquals("Linear algebra", day.ringSub());
    }

    @Test
    void togglingStartsPausesAndResumes() {
        day.toggle();
        assertEquals(State.RUNNING, day.timer().state());
        assertEquals("Pause", day.toggleLabel());

        day.toggle();
        assertEquals(State.PAUSED, day.timer().state());
        assertEquals("Resume", day.toggleLabel());
        assertEquals("Focus · paused", day.phaseLabel());

        day.toggle();
        assertEquals(State.RUNNING, day.timer().state());
    }

    @Test
    void aRunningSessionShowsItsUpNextAndPip() {
        day.toggle();
        Plan plan = day.timer().plan();

        assertEquals("Up next · 10 min break at 09:15", day.upNext());
        assertEquals(new DayState.Pip(false, true, false), day.pips(plan).getFirst());
    }

    // ---- the break prompt ----------------------------------------------------------------

    @Test
    void noPromptWhileRunning() {
        day.toggle();

        assertNull(day.prompt());
    }

    @Test
    void afterAFocusSessionThePromptOffersTheBreak() {
        finishNextBlock();

        DayState.Prompt p = day.prompt();
        assertEquals("Break time", p.title());
        assertEquals("Session 1 is done. A 10 min break is next.", p.message());
        assertEquals("Start break", p.startLabel());
        assertEquals("session", p.extendWhat());
    }

    @Test
    void afterABreakThePromptOffersTheNextSession() {
        finishNextBlock();
        day.timer().start();
        advanceMinutes(10);
        day.timer().tick();

        DayState.Prompt p = day.prompt();
        assertEquals("Break over", p.title());
        assertEquals("Ready for session 2?", p.message());
        assertEquals("Start session", p.startLabel());
        assertEquals("break", p.extendWhat());
    }

    @Test
    void afterTheLastBlockThereIsNothingToStart() {
        while (day.timer().next() != null) {
            int next = day.timer().next().start();
            seconds = Math.max(seconds, next * 60);
            finishNextBlock();
        }

        DayState.Prompt p = day.prompt();
        assertNull(p.startLabel());
        assertEquals("That was the last block of the day.", p.message());
        assertEquals(DayState.Phase.DONE, day.phase());
        assertEquals("Done for today", day.phaseLabel());
        assertEquals("Start over", day.toggleLabel());
        assertNull(day.upNext());
    }

    // ---- today -----------------------------------------------------------------------------

    @Test
    void todayCountsFinishedSessionsAndFocusTime() {
        finishNextBlock();
        Plan plan = day.timer().plan();

        assertEquals(1, day.coreDone());
        assertEquals("of 6 core sessions", day.ofLabel(plan));
        assertEquals("Stretch: 0 of 2", day.stretchLabel(plan));
        assertEquals("1 of 8 sessions complete", day.pipsLabel(plan));
        assertEquals("0 h 50 min", day.focusTimeText());
        assertFalse(day.goalReached(plan));
        List<DayState.Pip> pips = day.pips(plan);
        assertEquals(new DayState.Pip(true, false, false), pips.get(0));
        assertEquals(new DayState.Pip(false, false, true), pips.get(7));
    }

    @Test
    void theCoreGoalIsReachedAfterTheLastCoreSession() {
        while (day.coreDone() < 6) {
            int next = day.timer().next().start();
            seconds = Math.max(seconds, next * 60);
            finishNextBlock();
        }

        assertTrue(day.goalReached(day.timer().plan()));
    }

    @Test
    void aSessionCanGetItsOwnShorterLengthAndGoBackToNormal() {
        day.setSessionLength(2, 30);

        assertEquals(30, day.sessionLength(2));
        assertEquals(30, day.timer().plan().queue().stream().filter(b -> b.session() == 2).findFirst().orElseThrow().duration());

        day.setSessionLength(2, null);
        assertNull(day.sessionLength(2));
        assertEquals(50, day.timer().plan().queue().stream().filter(b -> b.session() == 2).findFirst().orElseThrow().duration());

        day.setSessionLength(2, 1);                                // clamped, not rejected
        assertEquals(5, day.sessionLength(2));
        day.setSessionLength(2, 50);                               // the usual length is no override
        assertNull(day.sessionLength(2));
    }

    @Test
    void theGapRunsFromTheSessionToTheNextFixedBlock() {
        var plan = day.timer().plan();
        var s4 = plan.queue().stream().filter(b -> b.session() == 4).findFirst().orElseThrow();
        var lunch = plan.blocks().stream().filter(b -> b.title().equals("Lunch")).findFirst().orElseThrow();

        assertEquals(lunch.start() - s4.start(), day.gapFrom(s4));
        day.setSessionLength(4, day.gapFrom(s4));                  // filling it leaves no break and no hole
        var filled = day.timer().plan().queue().stream().filter(b -> b.session() == 4).findFirst().orElseThrow();
        assertEquals(lunch.start(), filled.end());
    }

    @Test
    void otherAdjustmentsKeepTheManualLength() {
        day.setSessionLength(3, 25);

        day.pushBack();
        day.toggleDropStretch();
        day.setStart(day.start());

        assertEquals(25, day.sessionLength(3));
    }

    @Test
    void anEventCanBeEdited() {
        day.addEvent("Call", Minutes.parse("10:00"), 60);
        String id = day.adjustments().events().getFirst().id();

        day.updateEvent(id, "  Dentist ", Minutes.parse("11:00"), 45);

        FixedEvent e = day.adjustments().events().getFirst();
        assertEquals(id, e.id());
        assertEquals("Dentist", e.name());
        assertEquals(Minutes.parse("11:00"), e.start());
        assertEquals(Minutes.parse("11:45"), e.end());
        assertEquals(1, day.adjustments().events().size());
    }

    // ---- celebrations --------------------------------------------------------------------

    private final java.util.List<DayState.Celebration> celebrations = new java.util.ArrayList<>();

    @Test
    void aFinishedSessionCelebratesOnceAndABreakDoesNot() {
        day.setOnCelebrate(celebrations::add);

        finishNextBlock();                                         // session 1
        assertEquals(1, celebrations.size());
        assertEquals(DayState.CelebrationKind.SESSION, celebrations.getFirst().kind());
        assertEquals("Session 1 complete!", celebrations.getFirst().title());
        assertTrue(celebrations.getFirst().detail().contains("50 min of focus"), celebrations.getFirst().detail());
        assertTrue(celebrations.getFirst().detail().contains("1 of 6 core sessions"), celebrations.getFirst().detail());

        finishNextBlock();                                         // the break after it
        assertEquals(1, celebrations.size());
    }

    @Test
    void addingTimeToASessionDoesNotCelebrateItAgain() {
        day.setOnCelebrate(celebrations::add);
        finishNextBlock();

        day.timer().extend(10);
        advanceMinutes(10);
        day.timer().tick();

        assertEquals(1, celebrations.size());
    }

    @Test
    void aSkippedSessionDoesNotCelebrate() {
        day.setOnCelebrate(celebrations::add);
        day.timer().start();
        advanceMinutes(5);

        day.skip();

        assertTrue(celebrations.isEmpty());
    }

    @Test
    void finishingEarlyCelebratesTheSessionAtItsRealLength() {
        day.setOnCelebrate(celebrations::add);
        day.timer().start();
        advanceMinutes(20);

        day.finishEarly();

        assertEquals(1, celebrations.size());
        assertTrue(celebrations.getFirst().detail().contains("20 min of focus"), celebrations.getFirst().detail());
    }

    @Test
    void theEndOfTheDayHasItsOwnBiggerCelebration() {
        day.setOnCelebrate(celebrations::add);
        while (!day.timer().isDayOver()) {
            if (day.waiting()) {
                seconds = day.timer().next().start() * 60;         // a meal is on: wait for it to pass
            }
            finishNextBlock();
        }

        DayState.Celebration last = celebrations.getLast();
        assertEquals(DayState.CelebrationKind.DAY, last.kind());
        assertEquals("What a day!", last.title());
        assertEquals(1, celebrations.stream().filter(c -> c.kind() == DayState.CelebrationKind.DAY).count());
        assertEquals(8, celebrations.size());                      // 7 sessions, then the day (the last one is a session too)
    }

    // ---- a changed setup -------------------------------------------------------------------

    private DayConfig changed(java.util.function.UnaryOperator<SetupForm> edit) {
        return edit.apply(SetupForm.from(day.config())).toConfig();
    }

    @Test
    void updatingTheSetupKeepsTodaysProgress() {
        day.setTopic(1, "Chapter 3");
        day.setTopic(2, "Exercises");
        finishNextBlock();                                       // session 1 done
        day.timer().start();                                     // its break is running
        int doneBefore = store.completed();

        day.updateConfig(changed(f -> {
            f.chooseFocus(25);
            return f;
        }));

        assertEquals(doneBefore, store.completed());
        assertEquals(State.RUNNING, day.timer().state());
        assertEquals(BlockKind.BREAK, day.timer().current().kind());
        assertEquals("Chapter 3", day.topic(1));
        assertEquals("Exercises", day.topic(2));
        assertEquals(25, day.timer().upcoming().stream()
                .filter(b -> b.kind() == BlockKind.FOCUS).findFirst().orElseThrow().duration());
        assertEquals(2, day.timer().next().session());
    }

    @Test
    void updatingTheSetupKeepsTodaysAdjustments() {
        day.toggleMeal("di");                                    // dinner skipped today only
        day.addEvent("Call", Minutes.parse("10:00"), 30);

        day.updateConfig(changed(f -> {
            f.meals.get(1).skip = true;                          // lunch now ticked as skipped in setup
            return f;
        }));

        assertTrue(day.adjustments().skippedMeals().containsAll(java.util.Set.of("lu", "di")));
        assertEquals(1, day.adjustments().events().size());
    }

    // ---- dragging blocks -------------------------------------------------------------------

    private pomodoro.core.Block block(String title) {
        return day.timer().plan().blocks().stream().filter(b -> b.title().equals(title)).findFirst().orElseThrow();
    }

    private pomodoro.core.Block session(int n) {
        return day.timer().plan().blocks().stream()
                .filter(b -> b.kind() == BlockKind.FOCUS && b.session() == n).findFirst().orElseThrow();
    }

    /** No session or break overlaps a meal, the gym, an event or leisure. */
    private void assertNoOverlaps() {
        Plan plan = day.timer().plan();
        for (pomodoro.core.Block t : plan.queue()) {
            for (pomodoro.core.Block f : plan.blocks()) {
                if (!f.isTimed()) {
                    assertFalse(t.start() < f.end() && f.start() < t.end(), t.title() + " overlaps " + f.title());
                }
            }
        }
    }

    @Test
    void twoSessionsSwapTheirTopicsAndLengths() {
        day.setTopic(2, "Maths");
        day.setTopic(3, "History");
        day.setSessionLength(3, 30);

        day.swap(session(2), session(3));

        assertEquals("History", day.topic(2));
        assertEquals("Maths", day.topic(3));
        assertEquals(30, session(2).duration());
        assertEquals(50, session(3).duration());
    }

    @Test
    void aMealDroppedOnAnEarlierSessionTakesItsSpot() {
        pomodoro.core.Block s2 = session(2);

        day.swap(block("Lunch"), s2);

        assertEquals(s2.start(), block("Lunch").start());
        assertEquals(60, block("Lunch").duration());
        assertEquals(Minutes.parse("12:30"), day.config().meals().get(1).start());     // setup is untouched
        assertNoOverlaps();
    }

    @Test
    void aMealDroppedOnALaterSessionEndsWhereItEnded() {
        pomodoro.core.Block after = day.timer().plan().blocks().stream()
                .filter(b -> b.kind() == BlockKind.FOCUS && b.start() >= Minutes.parse("13:30"))
                .findFirst().orElseThrow();

        day.swap(after, block("Lunch"));

        assertEquals(after.end(), block("Lunch").end());
        assertNoOverlaps();
    }

    @Test
    void twoFixedBlocksTradePlaces() {
        day.swap(block("Lunch"), block("Gym"));

        assertEquals(Minutes.parse("12:30"), block("Gym").start());
        assertEquals(Minutes.parse("18:00"), block("Lunch").end());
        assertNoOverlaps();
    }

    @Test
    void anEventMovesWithItsLength() {
        day.addEvent("Call", Minutes.parse("15:00"), 30);

        day.swap(block("Call"), session(2));

        assertEquals(session(2).start() >= block("Call").end() || session(2).end() <= block("Call").start(), true);
        assertEquals(30, block("Call").duration());
        assertEquals(block("Call").start(), day.adjustments().events().getFirst().start());
        assertNoOverlaps();
    }

    @Test
    void breaksAndBlocksAlreadyStartedCannotBeDragged() {
        pomodoro.core.Block firstBreak = day.timer().plan().queue().stream()
                .filter(b -> b.kind() != BlockKind.FOCUS).findFirst().orElseThrow();
        assertFalse(day.canDrag(firstBreak));
        assertTrue(day.canDrag(session(1)));

        day.timer().start();
        assertFalse(day.canDrag(session(1)));
        assertFalse(day.canSwap(session(1), session(2)));

        seconds = Minutes.parse("12:45") * 60;                    // lunch has started
        assertFalse(day.canDrag(block("Lunch")));
    }

    @Test
    void movesSurviveAnUpdatedSetup() {
        day.swap(block("Lunch"), block("Gym"));

        day.updateConfig(SetupForm.from(day.config()).toConfig());

        assertEquals(Minutes.parse("12:30"), block("Gym").start());
    }
}
