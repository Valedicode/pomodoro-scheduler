package pomodoro.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PlannerTest {

    private static final DayConfig CFG = SpecDay.config();
    private static final DayAdjustments NORMAL = DayAdjustments.defaults(CFG);

    // ---- helpers -------------------------------------------------------------------------

    private static Plan plan(DayConfig cfg, DayAdjustments adj) {
        return Planner.plan(cfg, adj, List.of(), 0);
    }

    private static int t(String hhmm) {
        return Minutes.parse(hhmm);
    }

    private static String label(Block b) {
        return b.kind() == BlockKind.FOCUS
                ? "S" + b.session() + (b.stretch() ? "*" : "") + (b.shortened() ? "~" : "")
                : b.title();
    }

    private static List<String> lines(Plan p) {
        return p.blocks().stream()
                .map(b -> Minutes.format(b.start()) + "-" + Minutes.format(b.end()) + " " + label(b))
                .toList();
    }

    private static DayConfig rhythm(DayConfig c, int focus, int shortBreak, int longBreak) {
        return new DayConfig(c.wake(), c.finishBy(), c.meals(), c.gym(), c.leisure(),
                focus, shortBreak, longBreak, c.sessionsPerUnit(), c.buffer(), c.goals(), c.peak());
    }

    private static DayConfig unitOf(DayConfig c, int sessionsPerUnit) {
        return new DayConfig(c.wake(), c.finishBy(), c.meals(), c.gym(), c.leisure(),
                c.focus(), c.shortBreak(), c.longBreak(), sessionsPerUnit, c.buffer(), c.goals(), c.peak());
    }

    private static DayConfig gymAt(DayConfig c, String start) {
        return new DayConfig(c.wake(), c.finishBy(), c.meals(), new Window(true, t(start), c.gym().length()),
                c.leisure(), c.focus(), c.shortBreak(), c.longBreak(), c.sessionsPerUnit(), c.buffer(),
                c.goals(), c.peak());
    }

    /** No meals, gym or leisure: just sessions, 07:00 wake, so the first one starts at 08:00. */
    private static DayConfig bare() {
        return new DayConfig(t("07:00"), t("21:00"), List.of(), new Window(false, 0, 0), new Window(false, 0, 0),
                50, 10, 30, 4, 0, CFG.goals(), Peak.MORNING);
    }

    private static List<Block> focusBlocks(Plan p) {
        return p.blocks().stream().filter(b -> b.kind() == BlockKind.FOCUS).toList();
    }

    private static DayAdjustments withEvent(DayAdjustments a, String name, String from, String to) {
        return new DayAdjustments(a.dayType(), a.wake(), a.lateMinutes(), a.dropStretch(), a.skippedMeals(),
                List.of(new FixedEvent("e1", name, t(from), t(to))));
    }

    /** Timed blocks never overlap each other or a fixed block, and the day moves forward only. */
    private static void assertSane(Plan p) {
        List<Block> timed = p.queue();
        for (int i = 0; i < timed.size(); i++) {
            Block a = timed.get(i);
            if (i + 1 < timed.size()) {
                assertTrue(a.end() <= timed.get(i + 1).start(), "timed blocks overlap: " + label(a));
            }
            for (Block f : p.blocks()) {
                if (!f.isTimed() && f.kind() != BlockKind.WAKE) {
                    assertFalse(a.start() < f.end() && f.start() < a.end(),
                            label(a) + " overlaps " + f.title());
                }
            }
        }
    }

    // ---- the spec's example day ----------------------------------------------------------

    @Test
    void specExampleDayMatchesTheDesign() {
        Plan p = plan(CFG, NORMAL);

        assertEquals(List.of(
                "07:00-07:20 Wake up",
                "07:45-08:15 Breakfast",
                "08:25-09:15 S1", "09:15-09:25 Break",
                "09:25-10:15 S2", "10:15-10:25 Break",
                "10:25-11:15 S3", "11:15-11:25 Break",
                "11:25-12:15 S4",
                "12:30-13:30 Lunch",
                "13:40-14:30 S5", "14:30-14:40 Break",
                "14:40-15:30 S6", "15:30-15:40 Break",
                "15:40-16:30 S7*",
                "16:30-18:00 Gym",
                "18:30-19:30 Dinner",
                "19:40-20:30 S8*",
                "20:30-22:00 Leisure"), lines(p));
        assertEquals(8, p.placed());
        assertEquals(6, p.coreSessions());
        assertEquals(2, p.stretchSessions());
        assertTrue(p.fitsCore());
        assertSane(p);
    }

    @Test
    void aNormalDayIsEightCoreSessionsByDefault() {
        // decided: the default normal day is 8 core sessions and no stretch; the spec's day had 6 + 2
        DayConfig defaults = DayConfig.defaults();
        Plan p = plan(defaults, DayAdjustments.defaults(defaults));

        assertEquals(new Goal(8, 0), defaults.goals().get(DayType.NORMAL));
        assertEquals(8, p.placed());
        assertEquals(8, p.coreSessions());
        assertEquals(0, p.stretchSessions());
        assertTrue(p.fitsCore());
    }

    @Test
    void sessionsStartingBeforeNoonArePeakWhenMorningIsSharpest() {
        Plan p = plan(CFG, NORMAL);
        for (Block b : p.queue()) {
            if (b.kind() == BlockKind.FOCUS) {
                assertEquals(b.start() < t("12:00"), b.peak(), label(b));
            }
        }
    }

    // ---- rhythm --------------------------------------------------------------------------

    @Test
    void longBreakAfterFourSessionsWhenItFits() {
        List<BlockKind> breaks = plan(bare(), DayAdjustments.defaults(bare())).queue().stream()
                .map(Block::kind).filter(k -> k != BlockKind.FOCUS).toList();

        assertEquals(List.of(BlockKind.BREAK, BlockKind.BREAK, BlockKind.BREAK, BlockKind.LONG_BREAK,
                BlockKind.BREAK, BlockKind.BREAK, BlockKind.BREAK), breaks);
    }

    @Test
    void sessionLengthsFollowTheConfiguredRhythm_notAHardCoded50() {
        DayConfig cfg = rhythm(bare(), 25, 5, 30);
        Plan p = plan(cfg, DayAdjustments.defaults(cfg));

        for (Block b : p.queue()) {
            if (b.kind() == BlockKind.FOCUS) {
                assertEquals(25, b.duration(), label(b));
            } else {
                assertTrue(b.duration() == 5 || b.duration() == 30, "unexpected break length " + b.duration());
            }
        }
        assertEquals(8, p.placed());
    }

    @Test
    void sessionStreakRestartsAfterAMeal() {
        // Old scheduler never reset its unit counter after a meal. Lunch splits S2 | S3, so S4 is only
        // the second session in a row and must get a short break, not the long one.
        DayConfig base = bare();
        DayConfig cfg = new DayConfig(base.wake(), t("20:00"),
                List.of(new Meal("lu", "Lunch", t("09:50"), 30, false)),
                base.gym(), base.leisure(), 50, 10, 30, 4, 0,
                java.util.Map.of(
                        DayType.NORMAL, new Goal(8, 0), DayType.LIGHT, new Goal(4, 0), DayType.OFF, new Goal(2, 0)),
                Peak.MORNING);
        Plan p = plan(cfg, DayAdjustments.defaults(cfg));

        List<Block> queue = p.queue();
        int s4 = queue.indexOf(queue.stream().filter(b -> b.kind() == BlockKind.FOCUS && b.session() == 4)
                .findFirst().orElseThrow());
        assertEquals(BlockKind.BREAK, queue.get(s4 + 1).kind());
        assertEquals(t("12:10"), queue.get(s4).end());
        assertSane(p);
    }

    @Test
    void theUserChoosesHowManySessionsMakeOneUnit() {
        DayConfig cfg = unitOf(bare(), 2);
        List<BlockKind> breaks = plan(cfg, DayAdjustments.defaults(cfg)).queue().stream()
                .map(Block::kind).filter(k -> k != BlockKind.FOCUS).toList();

        // a long break after every second session: S1 short, S2 long, S3 short, ...
        assertEquals(List.of(BlockKind.BREAK, BlockKind.LONG_BREAK, BlockKind.BREAK, BlockKind.LONG_BREAK,
                BlockKind.BREAK, BlockKind.LONG_BREAK, BlockKind.BREAK), breaks);
    }

    @Test
    void aUnitNeedsAtLeastOneSession() {
        assertThrows(IllegalArgumentException.class, () -> unitOf(bare(), 0));
    }

    // ---- using gaps well -----------------------------------------------------------------

    @Test
    void shortBreaksShrinkJustEnoughToFitOneMoreSession() {
        // 08:00-09:45 is 105 minutes: two sessions need break <= 5, so the 10 minute break shrinks to 5.
        Plan p = plan(bare(), withEvent(DayAdjustments.defaults(bare()), "Call", "09:45", "10:15"));

        assertEquals(List.of("08:00-08:50 S1", "08:50-08:55 Break", "08:55-09:45 S2"), lines(p).subList(1, 4));
        assertSane(p);
    }

    @Test
    void breaksKeepTheirFullLengthWhenShrinkingWouldGainNothing() {
        for (Block b : plan(CFG, NORMAL).queue()) {
            if (b.kind() == BlockKind.BREAK) {
                assertEquals(10, b.duration());
            }
        }
    }

    @Test
    void aLeftoverGapBecomesAShortenedSessionThatCounts() {
        // A call at 10:00 leaves 35 minutes after S1 and 30 after S3. Full sessions cannot reach 8 any other way.
        Plan p = plan(CFG, withEvent(NORMAL, "Call", "10:00", "11:00"));

        List<Block> shortened = focusBlocks(p).stream().filter(Block::shortened).toList();
        assertEquals(List.of(45, 40), shortened.stream().map(Block::duration).toList());
        assertEquals(8, p.placed());
        assertTrue(p.fitsCore());
        assertSane(p);
    }

    @Test
    void shortenedSessionsFillOnlyTheSlotsFullOnesCannot() {
        Plan p = plan(CFG, withEvent(NORMAL, "Call", "10:00", "11:00"));

        // this day holds 6 full sessions on its own; the 2 shortened ones fill the 2 slots left over
        List<Block> full = focusBlocks(p).stream().filter(b -> !b.shortened()).toList();
        assertEquals(6, full.size());
        assertTrue(full.stream().allMatch(b -> b.duration() == 50));
    }

    @Test
    void shortenedSessionsNeverDisplaceFullOnes() {
        // A light day wants 4 sessions and the same gaps exist (35 min before the call, 30 after it),
        // but 4 full sessions fit anyway. Using the gaps for shortened sessions would cost full ones.
        DayAdjustments light = new DayAdjustments(DayType.LIGHT, t("07:00"), 0, false, Set.of(),
                List.of(new FixedEvent("e1", "Call", t("10:00"), t("11:00"))));
        Plan p = plan(CFG, light);

        assertEquals(4, p.placed());
        assertTrue(focusBlocks(p).stream().noneMatch(Block::shortened));
        assertTrue(focusBlocks(p).stream().allMatch(b -> b.duration() == 50));
    }

    @Test
    void noShortenedSessionWhenFullOnesAlreadyReachTheTarget() {
        assertTrue(focusBlocks(plan(CFG, NORMAL)).stream().noneMatch(Block::shortened));
    }

    @Test
    void aLeftoverBelowHalfASessionStaysEmpty() {
        // 18:10-18:30 is 20 minutes: less than half of 50, so no shortened session there
        Plan p = plan(CFG, NORMAL);

        assertTrue(p.queue().stream().noneMatch(b -> b.start() >= t("18:10") && b.end() <= t("18:30")));
    }

    // ---- a day that starts when the user does -----------------------------------------------

    private static Plan planFrom(String start, int late) {
        DayAdjustments a = DayAdjustments.startingAt(CFG, t(start));
        return plan(CFG, new DayAdjustments(a.dayType(), a.wake(), late, a.dropStretch(), a.skippedMeals(),
                a.events(), a.startAt()));
    }

    @Test
    void aDayThatStartsLateHasNoWakeBlockAndLeavesOutWhatIsOver() {
        Plan p = planFrom("14:00", 0);

        assertTrue(p.blocks().stream().noneMatch(b -> b.kind() == BlockKind.WAKE));
        assertTrue(p.blocks().stream().noneMatch(b -> b.title().equals("Breakfast") || b.title().equals("Lunch")));
        assertTrue(p.blocks().stream().anyMatch(b -> b.kind() == BlockKind.GYM));
        assertTrue(p.blocks().stream().anyMatch(b -> b.title().equals("Dinner")));
        Block first = p.queue().getFirst();
        assertEquals(BlockKind.FOCUS, first.kind());
        assertEquals(t("14:00"), first.start());          // right at the start, not an hour after
    }

    @Test
    void aStartDuringAMealPutsSessionsAfterIt() {
        Plan p = planFrom("13:00", 0);                    // lunch is 12:30-13:30

        assertTrue(p.blocks().stream().anyMatch(b -> b.title().equals("Lunch")));
        assertEquals(t("13:40"), p.queue().getFirst().start());   // after lunch and its 10 min buffer
    }

    @Test
    void startingAtTheSameTimeGivesTheSameSessionsAsTheSpecDay() {
        // the spec day's first session is 08:25; starting then must give the same sessions and breaks
        List<String> spec = lines(plan(CFG, NORMAL)).stream()
                .filter(l -> l.contains(" S") || l.endsWith(" Break")).toList();
        List<String> started = lines(planFrom("08:25", 0)).stream()
                .filter(l -> l.contains(" S") || l.endsWith(" Break")).toList();

        assertEquals(spec, started);
    }

    @Test
    void pushingBackMovesTheFirstSessionFromTheStart() {
        assertEquals(t("14:30"), planFrom("14:00", 30).queue().getFirst().start());
    }

    @Test
    void anEventThatIsAlreadyOverDropsOutButOneInProgressStays() {
        DayAdjustments a = DayAdjustments.startingAt(CFG, t("14:00"));
        DayAdjustments withEvents = new DayAdjustments(a.dayType(), a.wake(), 0, false, a.skippedMeals(),
                List.of(new FixedEvent("e1", "Done call", t("09:00"), t("10:00")),
                        new FixedEvent("e2", "Ongoing call", t("13:30"), t("14:30"))),
                a.startAt());
        Plan p = plan(CFG, withEvents);

        assertTrue(p.blocks().stream().noneMatch(b -> b.title().equals("Done call")));
        assertTrue(p.blocks().stream().anyMatch(b -> b.title().equals("Ongoing call")));
        assertEquals(t("14:30"), p.queue().getFirst().start());
    }

    // ---- bugs of the old scheduler -------------------------------------------------------

    @Test
    void planningFromNowAfterLunch_neverRunsBackwards() {
        // Old code produced a negative buffer ("14:00 - 13:30: Puffer") when lunch was already over.
        Plan p = Planner.plan(CFG, NORMAL, List.of(), t("14:00"));

        for (Block b : p.queue()) {
            assertTrue(b.start() >= t("14:00"), label(b) + " starts before now");
            assertTrue(b.duration() > 0);
        }
        assertSane(p);
    }

    @Test
    void gymAtTheSameTimeAsLunch_terminates() {
        // Old code looped forever when gym time equalled a meal time: no branch matched.
        DayConfig cfg = gymAt(CFG, "12:30");
        Plan p = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> plan(cfg, DayAdjustments.defaults(cfg)));

        assertNotNull(p);
        assertSane(p);
    }

    @Test
    void theDayNeverRunsPastTheFinishTime() {
        Plan p = plan(CFG, NORMAL);

        for (Block b : p.queue()) {
            assertTrue(b.end() <= CFG.finishBy(), label(b) + " ends after the finish time");
        }
    }

    // ---- adjusting today -----------------------------------------------------------------

    @Test
    void wakingAfterBreakfastSkipsItAndMovesTheFirstSession() {
        DayAdjustments late = new DayAdjustments(DayType.NORMAL, t("09:00"), 0, false, Set.of(), List.of());
        Plan p = plan(CFG, late);

        assertTrue(p.blocks().stream().noneMatch(b -> b.title().equals("Breakfast")));
        assertEquals(t("10:00"), p.queue().getFirst().start());
    }

    @Test
    void skippedMealFreesItsTimeForSessions() {
        DayAdjustments skipLunch = new DayAdjustments(DayType.NORMAL, t("07:00"), 0, false, Set.of("lu"), List.of());
        Plan p = plan(CFG, skipLunch);

        assertTrue(p.blocks().stream().noneMatch(b -> b.title().equals("Lunch")));
        assertSane(p);
    }

    @Test
    void pushBackDelaysTheFirstSession() {
        DayAdjustments pushed = new DayAdjustments(DayType.NORMAL, t("07:00"), 30, false, Set.of(), List.of());

        assertEquals(t("08:30"), plan(CFG, pushed).queue().getFirst().start());
    }

    @Test
    void droppingStretchLeavesOnlyCoreSessions() {
        DayAdjustments noStretch = new DayAdjustments(DayType.NORMAL, t("07:00"), 0, true, Set.of(), List.of());
        Plan p = plan(CFG, noStretch);

        assertEquals(6, p.placed());
        assertEquals(0, p.stretchSessions());
    }

    @Test
    void whenTimeIsShortStretchGoesFirst() {
        Plan p = plan(CFG, withEvent(NORMAL, "Call", "19:40", "20:30"));

        assertEquals(7, p.placed());
        assertEquals(6, p.coreSessions());
        assertEquals(1, p.stretchSessions());
        assertTrue(p.fitsCore());
        assertSane(p);
    }

    @Test
    void warnsWhenFewerSessionsFitThanTheCoreGoal() {
        Plan p = plan(CFG, withEvent(NORMAL, "Exam", "13:40", "19:40"));

        assertEquals(5, p.placed());
        assertFalse(p.fitsCore());
        assertSane(p);
    }

    @Test
    void lightDayStartsTheFreeEveningEarlier() {
        DayAdjustments light = new DayAdjustments(DayType.LIGHT, t("07:00"), 0, false, Set.of(), List.of());
        Plan p = plan(CFG, light);

        Block leisure = p.blocks().stream().filter(b -> b.kind() == BlockKind.LEISURE).findFirst().orElseThrow();
        assertEquals(t("20:00"), leisure.start());
        assertEquals(4, p.placed());
    }

    // ---- re-planning while the day runs --------------------------------------------------

    @Test
    void addedTimeDelaysEverythingAfterIt() {
        Plan original = plan(CFG, NORMAL);
        Block s1 = original.queue().getFirst();
        Block extended = new Block(s1.kind(), s1.title(), s1.start(), s1.end() + 10, s1.session(), s1.stretch(),
                s1.peak(), s1.shortened());

        Plan p = Planner.plan(CFG, NORMAL, List.of(extended), extended.end());

        List<Block> queue = p.queue();
        assertEquals(t("09:25"), queue.get(1).start());   // the break now starts 10 minutes later
        assertEquals(t("09:35"), queue.get(2).start());   // so does session 2
        assertEquals(8, p.placed());
        // lunch is fixed and S4 now ends too close to it for a break
        Block lunch = p.blocks().stream().filter(b -> b.title().equals("Lunch")).findFirst().orElseThrow();
        assertEquals(t("12:30"), lunch.start());
        Block s4 = queue.stream().filter(b -> b.kind() == BlockKind.FOCUS && b.session() == 4).findFirst().orElseThrow();
        assertEquals(t("12:25"), s4.end());
        assertEquals(BlockKind.FOCUS, queue.get(queue.indexOf(s4) + 1).kind());
    }

    @Test
    void waitingOnThePromptDelaysTheNextBlock() {
        Plan original = plan(CFG, NORMAL);
        Block s1 = original.queue().getFirst();   // 08:25-09:15, then the user sits on the prompt until 09:20

        Plan p = Planner.plan(CFG, NORMAL, List.of(s1), t("09:20"));

        assertEquals(t("09:20"), p.queue().get(1).start());
    }

    @Test
    void noBreakIsOwedOnceAFixedBlockHasPassedSinceTheLastSession() {
        // S7 ended at 16:30, then gym and dinner happened; back at 19:40 session 8 must be a full 50 minutes
        List<Block> upToS7 = plan(CFG, NORMAL).queue().subList(0, 12);
        assertEquals(7, upToS7.getLast().session());

        Plan p = Planner.plan(CFG, NORMAL, upToS7, t("19:40"));

        Block next = p.queue().get(12);
        assertEquals(BlockKind.FOCUS, next.kind());
        assertEquals(t("19:40"), next.start());
        assertEquals(50, next.duration());
        assertFalse(next.shortened());
    }

    @Test
    void replanningFromAnyPrefixOfTheDayReproducesTheSamePlan() {
        // the plain day, a day with shortened sessions, and a day where breaks shrink
        record Day(DayConfig cfg, DayAdjustments adj) {}
        DayConfig bare = bare();
        List<Day> days = List.of(
                new Day(CFG, NORMAL),
                new Day(CFG, withEvent(NORMAL, "Call", "10:00", "11:00")),
                new Day(bare, withEvent(DayAdjustments.defaults(bare), "Call", "09:45", "10:15")));

        for (Day day : days) {
            Plan full = plan(day.cfg(), day.adj());
            List<Block> queue = full.queue();
            for (int i = 1; i <= queue.size(); i++) {
                List<Block> committed = queue.subList(0, i);
                Plan again = Planner.plan(day.cfg(), day.adj(), committed, committed.getLast().end());
                assertEquals(full.blocks(), again.blocks(), "re-plan after " + i + " timed blocks differs");
            }
        }
    }

    // ---- manual session lengths ----------------------------------------------------------

    private static DayAdjustments withLength(DayAdjustments a, int session, int minutes) {
        return new DayAdjustments(a.dayType(), a.wake(), a.lateMinutes(), a.dropStretch(), a.skippedMeals(),
                a.events(), a.startAt(), java.util.Map.of(session, minutes));
    }

    @Test
    void aManualLengthMakesASessionFitAGapTheUsualOneDoesNot() {
        // 12:00 to lunch at 12:30 is 30 minutes: a normal session does not fit
        DayAdjustments a = withLength(DayAdjustments.startingAt(CFG, t("12:00")), 1, 20);

        Plan p = plan(CFG, a);

        Block s1 = p.queue().getFirst();
        assertEquals(t("12:00"), s1.start());
        assertEquals(t("12:20"), s1.end());
        assertTrue(s1.shortened());                              // shown as short, since it is under 50
        assertEquals(t("13:40"), p.queue().get(1).start());      // no break before lunch (lunch is the rest), then session 2
        // and session 2 has the usual length after it
        assertEquals(50, p.queue().get(1).duration());
    }

    @Test
    void aManualLengthOnlyChangesThatSession() {
        Plan usual = plan(CFG, DayAdjustments.startingAt(CFG, t("09:00")));
        Plan edited = plan(CFG, withLength(DayAdjustments.startingAt(CFG, t("09:00")), 2, 35));

        assertEquals(usual.queue().get(0), edited.queue().get(0));
        assertEquals(35, edited.queue().stream().filter(b -> b.session() == 2).findFirst().orElseThrow().duration());
        assertEquals(50, edited.queue().stream().filter(b -> b.session() == 3).findFirst().orElseThrow().duration());
    }

    @Test
    void manualLengthsMustBeSensible() {
        assertThrows(IllegalArgumentException.class, () -> withLength(NORMAL, 1, 4));
        assertThrows(IllegalArgumentException.class, () -> withLength(NORMAL, 1, 181));
    }

    @Test
    void noBreakIsPlacedRightBeforeAFixedBlock() {
        // the fixed block is the rest: no break runs into lunch, the gym, dinner or an event
        Plan p = plan(CFG, withEvent(NORMAL, "Call", "10:00", "11:00"));
        List<Block> all = p.blocks();
        for (int i = 0; i + 1 < all.size(); i++) {
            Block b = all.get(i);
            Block after = all.get(i + 1);
            if ((b.kind() == BlockKind.BREAK || b.kind() == BlockKind.LONG_BREAK) && !after.kind().isTimed()) {
                assertEquals(BlockKind.WAKE, after.kind(), b + " runs into " + after);
            }
        }
    }

    @Test
    void aGapBeforeAMealCanBeFilledCompletelyByAManualSession() {
        // 12:00 to lunch at 12:30: a 30 minute session fills it, and no break is squeezed in
        DayAdjustments a = withLength(DayAdjustments.startingAt(CFG, t("12:00")), 1, 30);

        Plan p = plan(CFG, a);

        assertEquals(t("12:00"), p.queue().get(0).start());
        assertEquals(t("12:30"), p.queue().get(0).end());
        assertEquals(BlockKind.FOCUS, p.queue().get(1).kind());
    }

    // ---- fixed blocks moved for today ----------------------------------------------------

    private static DayAdjustments moved(java.util.Map<String, Integer> moves) {
        return new DayAdjustments(NORMAL.dayType(), NORMAL.wake(), 0, false, NORMAL.skippedMeals(), List.of(), null,
                java.util.Map.of(), moves);
    }

    @Test
    void aMovedMealIsPlannedAtItsNewTimeAndSessionsFlowAroundIt() {
        Plan p = plan(CFG, moved(java.util.Map.of("lu", t("11:25"))));

        Block lunch = p.blocks().stream().filter(b -> b.title().equals("Lunch")).findFirst().orElseThrow();
        assertEquals(t("11:25"), lunch.start());
        assertEquals(t("12:25"), lunch.end());
        assertSane(p);
    }

    @Test
    void movedGymAndLeisureKeepTheirLength() {
        Plan p = plan(CFG, moved(java.util.Map.of(DayAdjustments.GYM, t("13:30"), DayAdjustments.LEISURE, t("19:30"))));

        Block gym = p.blocks().stream().filter(b -> b.kind() == BlockKind.GYM).findFirst().orElseThrow();
        Block leisure = p.blocks().stream().filter(b -> b.kind() == BlockKind.LEISURE).findFirst().orElseThrow();
        assertEquals(t("13:30"), gym.start());
        assertEquals(90, gym.duration());
        assertEquals(t("19:30"), leisure.start());
        assertEquals(90, leisure.duration());
        assertSane(p);
    }
}
