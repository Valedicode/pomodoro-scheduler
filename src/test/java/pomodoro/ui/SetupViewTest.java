package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicReference;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pomodoro.core.DayConfig;

/** Checks that the controls on the setup screen are wired to the form. Skipped without a display. */
class SetupViewTest {
    private SetupForm form;
    private SetupView view;
    private final AtomicReference<DayConfig> built = new AtomicReference<>();

    @BeforeAll
    static void toolkit() {
        Fx.start();
    }

    @BeforeEach
    void open() {
        Fx.run(() -> {
            form = SetupForm.defaults();
            view = new SetupView(form, built::set);
            Scene scene = new Scene(view.root(), 1200, 2400);
            scene.getStylesheets().add(App.class.getResource(App.STYLESHEET).toExternalForm());
            view.root().applyCss();
            view.root().layout();
        });
    }

    // ---- finding things ------------------------------------------------------------------

    private ToggleButton chip(String group, String text) {
        for (Node g : view.root().lookupAll(".chip-group")) {
            if (group.equals(g.getAccessibleText())) {
                for (Node c : g.lookupAll(".chip")) {
                    if (c instanceof ToggleButton b && text.equals(b.getText())) {
                        return b;
                    }
                }
            }
        }
        throw new AssertionError("no chip '" + text + "' in " + group);
    }

    private TextField field(String accessibleName) {
        for (Node n : view.root().lookupAll(".field")) {
            if (n instanceof TextField f && accessibleName.equals(f.getAccessibleText())) {
                return f;
            }
        }
        throw new AssertionError("no field " + accessibleName);
    }

    private Button buildButton() {
        return (Button) view.root().lookup(".primary");
    }

    private static void typeAndConfirm(TextField f, String text) {
        f.setText(text);
        f.fireEvent(new ActionEvent());
    }

    // ---- tests ---------------------------------------------------------------------------

    @Test
    void pickingAShortFocusLengthSelectsTheShortBreak() {
        Fx.run(() -> chip("Focus session length", "25 min").fire());

        assertEquals(25, form.focus);
        assertEquals(5, form.shortBreak);
        assertTrue(Fx.call(() -> chip("Break length", "5 min").isSelected()));
        assertFalse(Fx.call(() -> chip("Break length", "10 min").isSelected()));
    }

    @Test
    void aChipCannotBeSwitchedOff() {
        Fx.run(() -> chip("Focus session length", "50 min").fire());

        assertEquals(50, form.focus);
        assertTrue(Fx.call(() -> chip("Focus session length", "50 min").isSelected()));
    }

    @Test
    void aCustomLongBreakShowsItsFieldAndStoresWhatIsTyped() {
        TextField custom = field("Custom long break in minutes");
        assertFalse(Fx.call(() -> custom.getParent().isVisible()));

        Fx.run(() -> chip("Long break length", "Custom").fire());
        assertTrue(Fx.call(() -> custom.getParent().isVisible()));

        Fx.run(() -> typeAndConfirm(custom, "40"));
        assertEquals(40, form.longBreak);
    }

    @Test
    void presetLongBreaksHideTheCustomField() {
        Fx.run(() -> chip("Long break length", "Custom").fire());
        Fx.run(() -> chip("Long break length", "45 min").fire());

        assertEquals(45, form.longBreak);
        assertFalse(Fx.call(() -> field("Custom long break in minutes").getParent().isVisible()));
    }

    @Test
    void aBadTimeGoesBackAndAGoodOneIsAccepted() {
        TextField finish = field("Finish studying by");

        Fx.run(() -> typeAndConfirm(finish, "nonsense"));
        assertEquals("21:00", Fx.call(finish::getText));
        assertEquals(21 * 60, form.finishBy);

        Fx.run(() -> typeAndConfirm(finish, "22:30"));
        assertEquals("22:30", Fx.call(finish::getText));
        assertEquals(22 * 60 + 30, form.finishBy);
    }

    @Test
    void thereIsNoWakeUpQuestion() {
        assertTrue(Fx.call(() -> view.root().lookupAll(".field").stream()
                .noneMatch(n -> "Wake up time".equals(n.getAccessibleText()))));
    }

    @Test
    void finishingAtMidnightDisablesBuildUntilItIsFixed() {
        TextField finish = field("Finish studying by");

        Fx.run(() -> typeAndConfirm(finish, "00:00"));
        assertTrue(Fx.call(() -> buildButton().isDisabled()));
        Label problem = (Label) view.root().lookup(".problem");
        assertNotNull(problem);
        assertTrue(Fx.call(() -> problem.getText().contains("after 00:00")));

        Fx.run(() -> typeAndConfirm(finish, "21:00"));
        assertFalse(Fx.call(() -> buildButton().isDisabled()));
    }

    @Test
    void buildHandsOverTheConfig() {
        Fx.run(() -> buildButton().fire());

        assertEquals(DayConfig.defaults(), built.get());
    }

    @Test
    void whileADayRunsSetupOffersUpdateOrANewSchedule() {
        AtomicReference<DayConfig> updated = new AtomicReference<>();
        SetupView running = Fx.call(() -> {
            SetupView v = new SetupView(SetupForm.defaults(), built::set, updated::set);
            new Scene(v.root(), 1200, 2400);
            v.root().applyCss();
            v.root().layout();
            return v;
        });
        Button update = (Button) running.root().lookup("#update-day");
        Button fresh = (Button) running.root().lookup("#build-day");
        assertNotNull(update);
        assertEquals("New schedule", fresh.getText());

        Fx.run(update::fire);
        assertEquals(DayConfig.defaults(), updated.get());
        assertEquals(null, built.get());

        Fx.run(fresh::fire);
        assertEquals(DayConfig.defaults(), built.get());
    }
}
