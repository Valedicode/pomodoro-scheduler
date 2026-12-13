package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pomodoro.core.DayConfig;
import pomodoro.core.Minutes;
import pomodoro.session.InMemorySessionStore;
import pomodoro.timer.PomodoroTimer.State;

/** Clicks the real buttons of the day screen and checks the timer and the plan follow. Skipped without a display. */
class DayViewTest {
    private int seconds = Minutes.parse("08:25") * 60;
    private DayState day;
    private DayView view;

    @BeforeAll
    static void toolkit() {
        Fx.start();
    }

    @BeforeEach
    void open() {
        Fx.run(() -> {
            day = new DayState(pomodoro.core.SpecDay.config(), () -> seconds, new InMemorySessionStore());
            view = new DayView(day, () -> {}, () -> {});
            Scene scene = new Scene(view.root(), 1280, 1000);
            scene.getStylesheets().add(App.class.getResource(App.STYLESHEET).toExternalForm());
            view.root().applyCss();
            view.root().layout();
        });
    }

    @AfterEach
    void close() {
        Fx.run(view::dispose);
    }

    private Node node(String id) {
        Node n = view.root().lookup("#" + id);
        if (n == null) {
            throw new AssertionError("no node #" + id);
        }
        return n;
    }

    private void click(String id) {
        Fx.run(() -> ((Button) node(id)).fire());
    }

    private boolean shown(String id) {
        return Fx.call(() -> node(id).isVisible());
    }

    /** Lets the running block run out, the way the clock would. */
    private void runOut() {
        seconds += day.timer().remainingSeconds();
        Fx.run(() -> {
            day.timer().tick();
            view.root().applyCss();
        });
    }

    private void press(javafx.scene.input.KeyCode code) {
        Fx.run(() -> javafx.event.Event.fireEvent(view.root(), new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)));
    }

    @Test
    void spaceStartsAndPausesLikeTheMainButton() {
        press(javafx.scene.input.KeyCode.SPACE);
        assertEquals(State.RUNNING, day.timer().state());

        press(javafx.scene.input.KeyCode.SPACE);
        assertEquals(State.PAUSED, day.timer().state());

        press(javafx.scene.input.KeyCode.A);                      // other keys do nothing
        assertEquals(State.PAUSED, day.timer().state());
    }

    @Test
    void spaceIsLeftAloneWhileTypingATopic() {
        javafx.scene.control.TextArea topic = Fx.call(
                () -> (javafx.scene.control.TextArea) view.root().lookup(".topic"));
        Fx.run(topic::requestFocus);

        press(javafx.scene.input.KeyCode.SPACE);

        assertEquals(State.IDLE, day.timer().state());
    }

    @Test
    void theSoundSwitchTurnsTheChimeOff() {
        assertTrue(day.soundEnabled());
        Fx.run(() -> ((javafx.scene.control.CheckBox) node("sound")).fire());
        assertFalse(day.soundEnabled());
    }

    @Test
    void finishEarlyCountsTheSessionAndOpensThePrompt() {
        assertFalse(Fx.call(() -> node("timer-finish").isVisible()));    // only while a block runs
        click("timer-toggle");
        seconds += 20 * 60;

        click("timer-finish");

        assertEquals(State.PROMPT, day.timer().state());
        assertEquals(1, day.coreDone());
        assertTrue(shown("break-prompt"));
        assertFalse(Fx.call(() -> node("timer-finish").isVisible()));
    }

    @Test
    void aSessionCanBeMadeShorterFromTheTimetable() {
        int start = day.timer().plan().queue().stream().filter(b -> b.session() == 2).findFirst().orElseThrow().start();
        assertFalse(shown("block-editor"));

        click("edit-focus-" + start);
        assertTrue(shown("block-editor"));
        click("edit-quick-35");
        click("edit-save");

        assertEquals(35, day.sessionLength(2));
        assertFalse(shown("block-editor"));
        assertEquals(35, day.timer().plan().queue().stream().filter(b -> b.session() == 2).findFirst().orElseThrow().duration());

        click("edit-focus-" + start);                           // and back to the usual length
        click("edit-usual");
        click("edit-save");
        assertEquals(null, day.sessionLength(2));
    }

    @Test
    void fillGapSetsTheLengthToTheTimeBeforeTheNextMeal() {
        var plan = day.timer().plan();
        var s4 = plan.queue().stream().filter(b -> b.session() == 4).findFirst().orElseThrow();
        var lunch = plan.blocks().stream().filter(b -> b.title().equals("Lunch")).findFirst().orElseThrow();

        click("edit-focus-" + s4.start());
        click("edit-fill");
        click("edit-save");

        assertEquals(lunch.start() - s4.start(), day.sessionLength(4));
    }

    @Test
    void cancelLeavesTheSessionAlone() {
        int start = day.timer().plan().queue().stream().filter(b -> b.session() == 2).findFirst().orElseThrow().start();

        click("edit-focus-" + start);
        click("edit-quick-15");
        click("edit-cancel");

        assertEquals(null, day.sessionLength(2));
        assertFalse(shown("block-editor"));
    }

    @Test
    void anEventCanBeEditedAndRemovedFromTheTimetable() {
        click("add-event");                                     // 18:00 to 19:00 by default
        int start = day.adjustments().events().getFirst().start();

        click("edit-event-" + start);
        Fx.run(() -> ((javafx.scene.control.TextField) node("edit-name")).setText("Dentist"));
        click("edit-save");
        assertEquals("Dentist", day.adjustments().events().getFirst().name());

        click("edit-event-" + start);
        click("edit-remove");
        assertTrue(day.adjustments().events().isEmpty());
    }

    @Test
    void aFinishedSessionPopsUpTheCelebrationAndClickingClosesIt() {
        assertFalse(shown("celebration"));
        click("timer-toggle");
        runOut();

        assertTrue(shown("celebration"));
        assertTrue(shown("break-prompt"));
        // one card: the celebration is part of the prompt, not a layer over it
        assertTrue(Fx.call(() -> node("break-prompt").lookup("#celebration") == node("celebration")));

        Fx.run(() -> ((CelebrationView) node("celebration")).close());
        assertFalse(shown("celebration"));
    }

    @Test
    void theCelebrationTypesItsMessageOut() throws InterruptedException {
        click("timer-toggle");
        runOut();

        String text = "";
        for (int i = 0; i < 60 && !text.contains("core sessions done"); i++) {
            Thread.sleep(100);
            text = Fx.call(() -> ((CelebrationView) node("celebration")).shownText());
        }
        assertTrue(text.startsWith("Session 1 complete!"), text);
        assertTrue(text.contains("1 of 6 core sessions done"), text);
    }

    @Test
    void theMainButtonStartsAndPauses() {
        assertEquals("Start", Fx.call(() -> ((Button) node("timer-toggle")).getText()));

        click("timer-toggle");
        assertEquals(State.RUNNING, day.timer().state());
        assertEquals("Pause", Fx.call(() -> ((Button) node("timer-toggle")).getText()));

        click("timer-toggle");
        assertEquals(State.PAUSED, day.timer().state());
    }

    @Test
    void thePromptOpensWhenASessionEndsAndStartsTheBreak() {
        assertFalse(shown("break-prompt"));
        click("timer-toggle");
        runOut();

        assertTrue(shown("break-prompt"));
        assertEquals("Start break", Fx.call(() -> ((Button) node("prompt-start")).getText()));
        assertEquals(1, day.coreDone());

        click("prompt-start");
        assertEquals(State.RUNNING, day.timer().state());
        assertEquals(10 * 60, day.timer().remainingSeconds());
        assertFalse(shown("break-prompt"));
    }

    @Test
    void addingMinutesTakesTheSessionUpAgainAndDelaysTheRest() {
        click("timer-toggle");
        runOut();
        int breakStart = day.timer().next().start();

        click("prompt-extend-10");

        assertEquals(State.RUNNING, day.timer().state());
        assertEquals(10 * 60, day.timer().remainingSeconds());
        assertEquals(1, day.coreDone());                          // counted once, not again
        runOut();
        assertEquals(breakStart + 10, day.timer().next().start()); // everything after moved by 10 minutes
        assertEquals(1, day.coreDone());
    }

    @Test
    void notNowClosesThePromptAndTheMainButtonStillStartsTheBreak() {
        click("timer-toggle");
        runOut();

        click("prompt-dismiss");
        assertFalse(shown("break-prompt"));
        assertEquals(State.PROMPT, day.timer().state());

        click("timer-toggle");
        assertEquals(State.RUNNING, day.timer().state());
        assertEquals(10 * 60, day.timer().remainingSeconds());
    }

    @Test
    void skippingTheBreakGoesStraightToTheNextSession() {
        click("timer-toggle");
        runOut();
        click("prompt-dismiss");

        click("timer-skip");
        click("timer-toggle");

        assertEquals(50 * 60, day.timer().remainingSeconds());
        assertEquals("Session 2 of 8", day.sessionLabel(day.timer().plan()));
    }

    @Test
    void theAdjustPanelReflowsTheDay() {
        click("push-back");
        assertEquals(30, day.adjustments().lateMinutes());
        assertTrue(shown("undo-push"));

        click("undo-push");
        assertEquals(0, day.adjustments().lateMinutes());
        assertFalse(shown("undo-push"));

        click("drop-stretch");
        assertEquals(6, day.timer().plan().placed());

        click("meal-lu");
        assertTrue(day.adjustments().skippedMeals().contains("lu"));
    }

    @Test
    void addAndRemoveAnEvent() {
        click("add-event");
        assertEquals(1, day.adjustments().events().size());

        String id = day.adjustments().events().getFirst().id();
        click("remove-" + id);
        assertTrue(day.adjustments().events().isEmpty());
    }
}
