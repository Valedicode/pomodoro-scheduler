package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.scene.control.Button;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pomodoro.core.DayConfig;
import pomodoro.core.Minutes;
import pomodoro.session.InMemorySessionStore;
import pomodoro.timer.PomodoroTimer.State;

/** The pop-up for a block that ran out while the app was not being looked at. Skipped without a display. */
class EndPopupTest {
    private int seconds = Minutes.parse("08:25") * 60;
    private boolean appFocused;
    private DayState day;
    private EndPopup popup;
    private final List<Boolean> window = new ArrayList<>();
    private final AtomicInteger openedApp = new AtomicInteger();

    @BeforeAll
    static void toolkit() {
        Fx.start();
    }

    @BeforeEach
    void open() {
        Fx.run(() -> {
            day = new DayState(DayConfig.defaults(), () -> seconds, new InMemorySessionStore());
            popup = new EndPopup(day, () -> appFocused, openedApp::incrementAndGet, window::add);
        });
    }

    private void runOutASession() {
        Fx.run(() -> {
            day.toggle();
            seconds += day.timer().remainingSeconds();
            day.timer().tick();
        });
    }

    private Button button(String id) {
        return (Button) popup.root().getChildrenUnmodifiable().stream()
                .flatMap(n -> n instanceof javafx.scene.layout.HBox box ? box.getChildren().stream()
                        : java.util.stream.Stream.of(n))
                .filter(n -> id.equals(n.getId()))
                .findFirst().orElseThrow();
    }

    private void click(String id) {
        Fx.run(() -> button(id).fire());
    }

    @Test
    void opensWhenABlockRunsOutAndTheAppIsNotFocused() {
        runOutASession();
        assertEquals(List.of(true), window);
        assertEquals("Start break", Fx.call(() -> button("popup-start").getText()));
    }

    @Test
    void staysAwayWhileTheAppIsBeingLookedAt() {
        appFocused = true;
        runOutASession();
        assertEquals(List.of(), window);
    }

    @Test
    void startingFromItStartsTheBreakAndClosesIt() {
        runOutASession();
        click("popup-start");
        assertEquals(State.RUNNING, day.timer().state());
        assertEquals(List.of(true, false), window);
    }

    @Test
    void addingTimeFromItContinuesTheSession() {
        runOutASession();
        click("popup-extend-5");
        assertEquals(State.RUNNING, day.timer().state());
        assertEquals(5 * 60, day.timer().remainingSeconds());
        assertEquals(List.of(true, false), window);
    }

    @Test
    void closesWhenTheBlockIsAnsweredInTheApp() {
        runOutASession();
        Fx.run(day::toggle);
        assertEquals(List.of(true, false), window);
    }

    @Test
    void openAppClosesItAndBringsTheAppUp() {
        runOutASession();
        click("popup-open");
        assertEquals(1, openedApp.get());
        assertEquals(List.of(true, false), window);
        assertEquals(State.PROMPT, day.timer().state());
    }

    private CelebrationView celebration() {
        return (CelebrationView) popup.root().getChildren().stream()
                .filter(n -> n instanceof CelebrationView).findFirst().orElseThrow();
    }

    @Test
    void theCelebrationPlaysInThePopUpAboveTheChoices() {
        runOutASession();

        assertEquals(true, Fx.call(() -> celebration().isOpen()));
        assertEquals(0, Fx.call(() -> popup.root().getChildren().indexOf(celebration())));
    }

    @Test
    void noCelebrationInThePopUpForABreak() {
        runOutASession();
        click("popup-start");
        Fx.run(() -> {
            seconds += day.timer().remainingSeconds();
            day.timer().tick();                                  // the break runs out, still not focused
        });

        assertEquals(List.of(true, false, true), window);
        assertEquals(false, Fx.call(() -> celebration().isOpen()));
    }

    @Test
    void closingThePopUpEndsItsCelebration() {
        runOutASession();
        Fx.run(day::toggle);

        assertEquals(false, Fx.call(() -> celebration().isOpen()));
    }
}
