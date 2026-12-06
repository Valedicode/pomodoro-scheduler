package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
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

/** The small always-on-top timer: its buttons drive the same timer as the day screen. Skipped without a display. */
class MiniViewTest {
    private int seconds = Minutes.parse("08:25") * 60;
    private DayState day;
    private MiniView view;
    private final AtomicInteger expanded = new AtomicInteger();
    private final AtomicInteger prompts = new AtomicInteger();

    @BeforeAll
    static void toolkit() {
        Fx.start();
    }

    @BeforeEach
    void open() {
        Fx.run(() -> {
            day = new DayState(DayConfig.defaults(), () -> seconds, new InMemorySessionStore());
            view = new MiniView(day, expanded::incrementAndGet);
            view.onPrompt(prompts::incrementAndGet);
            Scene scene = new Scene(view.root(), 320, 330);
            scene.getStylesheets().add(App.class.getResource(App.STYLESHEET).toExternalForm());
            view.root().applyCss();
            view.root().layout();
        });
    }

    @AfterEach
    void close() {
        Fx.run(view::dispose);
    }

    private Button button(String id) {
        return (Button) view.root().lookup("#" + id);
    }

    private void click(String id) {
        Fx.run(() -> button(id).fire());
    }

    private boolean visible(String id) {
        return Fx.call(() -> button(id).isVisible() && button(id).getParent().isVisible());
    }

    private void runOut() {
        seconds += day.timer().remainingSeconds();
        Fx.run(() -> day.timer().tick());
    }

    @Test
    void startsAndPausesTheSameTimer() {
        click("mini-toggle");
        assertEquals(State.RUNNING, day.timer().state());
        assertEquals("Pause", Fx.call(() -> button("mini-toggle").getText()));

        click("mini-toggle");
        assertEquals(State.PAUSED, day.timer().state());
    }

    @Test
    void whenASessionEndsItOffersTheBreakAndExtraMinutesAndComesToTheFront() {
        assertFalse(visible("mini-extend-5"));
        click("mini-toggle");
        runOut();

        assertTrue(visible("mini-extend-5"));
        assertEquals("Start break", Fx.call(() -> button("mini-toggle").getText()));
        assertEquals(1, prompts.get());

        click("mini-extend-5");
        assertEquals(State.RUNNING, day.timer().state());
        assertEquals(5 * 60, day.timer().remainingSeconds());
        assertFalse(visible("mini-extend-5"));
    }

    @Test
    void theStartButtonStartsTheBreakFromThePrompt() {
        click("mini-toggle");
        runOut();

        click("mini-toggle");

        assertEquals(State.RUNNING, day.timer().state());
        assertEquals(10 * 60, day.timer().remainingSeconds());
    }

    @Test
    void openFullDayCallsBack() {
        click("mini-expand");

        assertEquals(1, expanded.get());
    }
}
