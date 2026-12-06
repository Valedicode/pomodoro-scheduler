package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pomodoro.core.DayConfig;
import pomodoro.core.Minutes;
import pomodoro.session.InMemorySessionStore;

/** The light/dark switch reaches stylesheets, controls and the things drawn in code. Skipped without a display. */
class ThemeTest {
    private static final String DARK_SHEET = "dark.css";

    @BeforeAll
    static void toolkit() {
        Fx.start();
    }

    @BeforeEach
    @AfterEach
    void startLight() {
        Fx.run(() -> Theme.setDark(false));
    }

    private static boolean hasDarkSheet(Scene scene) {
        return scene.getStylesheets().stream().anyMatch(s -> s.endsWith(DARK_SHEET));
    }

    @Test
    void aSceneGetsTheDarkStylesheetOnlyWhileDarkIsOn() {
        Scene scene = Fx.call(() -> {
            Scene s = new Scene(new StackPane(), 100, 100);
            Theme.attach(s);
            return s;
        });
        assertFalse(Fx.call(() -> hasDarkSheet(scene)));

        Fx.run(() -> Theme.setDark(true));
        assertTrue(Fx.call(() -> hasDarkSheet(scene)));
        assertEquals(1, Fx.call(() -> scene.getStylesheets().stream().filter(x -> x.endsWith(DARK_SHEET)).count()));

        Fx.run(() -> Theme.setDark(false));
        assertFalse(Fx.call(() -> hasDarkSheet(scene)));
    }

    @Test
    void darkColoursActuallyChangeTheTokens() {
        Scene scene = Fx.call(() -> {
            StackPane root = new StackPane();
            root.getStyleClass().add("page");
            Scene s = new Scene(root, 100, 100);
            s.getStylesheets().add(App.class.getResource(App.STYLESHEET).toExternalForm());
            Theme.attach(s);
            return s;
        });
        javafx.scene.paint.Paint light = Fx.call(() -> {
            scene.getRoot().applyCss();
            return ((javafx.scene.layout.Region) scene.getRoot()).getBackground().getFills().getFirst().getFill();
        });

        Fx.run(() -> Theme.setDark(true));
        javafx.scene.paint.Paint dark = Fx.call(() -> {
            scene.getRoot().applyCss();
            return ((javafx.scene.layout.Region) scene.getRoot()).getBackground().getFills().getFirst().getFill();
        });

        assertEquals(javafx.scene.paint.Color.web("#F6F5F2"), light);
        assertEquals(javafx.scene.paint.Color.web("#161513"), dark);
    }

    @Test
    void theHeaderSwitchesStayInStep() {
        CheckBox a = Fx.call(Theme::switchControl);
        CheckBox b = Fx.call(Theme::switchControl);

        Fx.run(a::fire);

        assertTrue(Theme.isDark());
        assertTrue(Fx.call(b::isSelected));

        Fx.run(b::fire);
        assertFalse(Theme.isDark());
        assertFalse(Fx.call(a::isSelected));
    }

    @Test
    void codeDrawnColoursFollowTheTheme() {
        var lightInk = Theme.ink();
        Fx.run(() -> Theme.setDark(true));

        assertNotEquals(lightInk, Theme.ink());
        assertNotEquals(javafx.scene.paint.Color.WHITE, Theme.onInk());     // glyphs on the light dark-mode button
    }

    @Test
    void theDayScreenRedrawsItsBlocksTheMomentTheThemeFlips() {
        int[] seconds = {Minutes.parse("08:25") * 60};
        DayState day = new DayState(DayConfig.defaults(), () -> seconds[0], new InMemorySessionStore());
        DayView view = Fx.call(() -> new DayView(day, () -> {}, () -> {}));
        try {
            Fx.run(() -> {
                new Scene(view.root(), 1280, 900).getStylesheets()
                        .add(App.class.getResource(App.STYLESHEET).toExternalForm());
                view.root().applyCss();
                view.root().layout();
            });
            String lightBreak = Fx.call(() -> blockStyle(view, "Break"));

            Fx.run(() -> Theme.setDark(true));
            String darkBreak = Fx.call(() -> blockStyle(view, "Break"));

            assertNotEquals(lightBreak, darkBreak);
            assertTrue(darkBreak.contains("#1E3A33"), darkBreak);
        } finally {
            Fx.run(view::dispose);
        }
    }

    /** The inline style of the timetable block whose accessible text starts with the given title. */
    private static String blockStyle(DayView view, String title) {
        return view.root().lookupAll(".card").stream()
                .flatMap(card -> ((javafx.scene.Parent) card).lookupAll("*").stream())
                .filter(n -> n.getAccessibleText() != null && n.getAccessibleText().startsWith(title))
                .findFirst().orElseThrow().getStyle();
    }
}
