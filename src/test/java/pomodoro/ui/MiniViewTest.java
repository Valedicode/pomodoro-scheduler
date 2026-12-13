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
        int planned = Fx.call(() -> day.timer().next().duration());

        click("mini-toggle");

        assertEquals(State.RUNNING, day.timer().state());
        assertEquals(pomodoro.core.BlockKind.BREAK, Fx.call(() -> day.timer().current().kind()));
        assertEquals(planned * 60, day.timer().remainingSeconds());
    }

    @Test
    void finishEarlyIsOnlyThereWhileABlockRunsAndCountsTheSession() {
        assertFalse(visible("mini-finish"));
        click("mini-toggle");
        assertTrue(visible("mini-finish"));
        seconds += 20 * 60;

        click("mini-finish");

        assertEquals(State.PROMPT, day.timer().state());
        assertEquals(1, day.coreDone());
        assertFalse(visible("mini-finish"));
        assertTrue(visible("mini-extend-5"));
    }

    @Test
    void aFinishedSessionCelebratesInTheSmallWindowToo() {
        javafx.scene.Node celebration = Fx.call(() -> view.root().lookup("#celebration"));
        assertFalse(Fx.call(celebration::isVisible));
        click("mini-toggle");

        runOut();

        assertTrue(Fx.call(celebration::isVisible));
        Fx.run(() -> celebration.getOnMouseClicked().handle(null));      // a click closes it
        assertFalse(Fx.call(celebration::isVisible));
    }

    @Test
    void openFullDayCallsBack() {
        click("mini-expand");

        assertEquals(1, expanded.get());
    }

    // ---- the window itself ------------------------------------------------------------------

    /** A second mini view in a real window: the one from open() already sits in a scene of its own. */
    private static final class Window {
        final int[] seconds = {Minutes.parse("08:25") * 60};
        final DayState day = new DayState(DayConfig.defaults(), () -> seconds[0], new InMemorySessionStore());
        final MiniView view;
        final javafx.stage.Stage stage;

        Window() {
            view = Fx.call(() -> new MiniView(day, () -> {}));
            stage = Fx.call(() -> {
                javafx.stage.Stage s = new javafx.stage.Stage(javafx.stage.StageStyle.UTILITY);
                view.configure(s);
                s.show();
                return s;
            });
            settle();
        }

        /** Lets the queued size adjustments run. */
        void settle() {
            Fx.run(() -> {});
            Fx.run(() -> {});
        }

        int timeFontSize() {
            String style = Fx.call(() -> view.root().lookup(".mini-time").getStyle());
            String digits = style.chars().filter(Character::isDigit)
                    .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
            return Integer.parseInt(digits);
        }

        /** Resizing a native window is asynchronous: waits up to two seconds for the time to reach a size. */
        int timeFontSizeOnceIt(java.util.function.IntPredicate reached) {
            int size = timeFontSize();
            for (int i = 0; i < 40 && !reached.test(size); i++) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                size = timeFontSize();
            }
            return size;
        }

        void close() {
            Fx.run(() -> {
                view.dispose();
                stage.hide();
            });
        }
    }

    @Test
    void theWindowIsSmallOnTopAndCanBeResized() {
        Window w = new Window();
        try {
            assertTrue(Fx.call(w.stage::isResizable));
            assertTrue(Fx.call(w.stage::isAlwaysOnTop));
            assertTrue(Fx.call(w.stage::getWidth) < 500);
            double height = Fx.call(w.stage::getHeight);
            assertTrue(height > 150 && height < 400, "it opens " + height + " px tall");
            assertEquals(MiniView.MIN_WIDTH, Fx.call(w.stage::getMinWidth));
        } finally {
            w.close();
        }
    }

    @Test
    void theTimeGrowsAndShrinksWithTheWindow() {
        Window w = new Window();
        try {
            int normal = w.timeFontSize();

            Fx.run(() -> w.stage.setWidth(640));
            int wide = w.timeFontSizeOnceIt(size -> size > normal + 20);
            assertTrue(wide > normal + 20, "wide " + wide + " vs normal " + normal);

            Fx.run(() -> w.stage.setWidth(MiniView.MIN_WIDTH));
            int narrow = w.timeFontSizeOnceIt(size -> size < normal);
            assertTrue(narrow < normal, "narrow " + narrow + " vs normal " + normal);
            assertTrue(narrow >= 30);
        } finally {
            w.close();
        }
    }

    @Test
    void theWindowGrowsWhenThePromptOpensSoNothingIsCutOff() {
        Window w = new Window();
        try {
            double before = Fx.call(w.stage::getHeight);
            Fx.run(() -> w.day.timer().start());
            w.seconds[0] += w.day.timer().remainingSeconds();
            Fx.run(() -> w.day.timer().tick());                  // the session runs out: the prompt opens
            w.settle();

            double after = Fx.call(w.stage::getHeight);
            assertTrue(after > before, "height " + before + " -> " + after);
            assertTrue(after >= Fx.call(w.stage::getMinHeight));
        } finally {
            w.close();
        }
    }
}
