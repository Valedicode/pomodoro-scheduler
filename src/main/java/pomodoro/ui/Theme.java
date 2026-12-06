package pomodoro.ui;

import java.net.URL;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.paint.Color;

/**
 * Light or dark. The choice is one switch for the whole app, kept for the session. It starts from the
 * system setting. Colours live in the stylesheets: {@code app.css} holds the light tokens and
 * {@code dark.css}, added on top while dark is on, overrides them. Only colours that code has to pick
 * itself are here.
 */
final class Theme {
    private static final String DARK_CSS = "/pomodoro/ui/dark.css";
    private static final BooleanProperty DARK = new SimpleBooleanProperty(false);

    private Theme() {}

    static BooleanProperty darkProperty() {
        return DARK;
    }

    static boolean isDark() {
        return DARK.get();
    }

    static void setDark(boolean dark) {
        DARK.set(dark);
    }

    /** Takes the system's light or dark setting as the starting point. Does nothing if it cannot be read. */
    static void useSystemScheme() {
        try {
            DARK.set(Platform.getPreferences().getColorScheme() == ColorScheme.DARK);
        } catch (RuntimeException | LinkageError unavailable) {
            // keep light
        }
    }

    /** The "Dark" checkbox for a header. It follows the switch, so two screens never disagree. */
    static CheckBox switchControl() {
        CheckBox box = new CheckBox("Dark");
        box.setId("dark-switch");
        box.setSelected(DARK.get());
        box.selectedProperty().addListener((obs, was, now) -> DARK.set(now));
        ChangeListener<Boolean> follow = (obs, was, now) -> box.setSelected(now);
        box.getProperties().put("theme-follow", follow);              // the box holds it, the switch holds it weakly
        DARK.addListener(new WeakChangeListener<>(follow));
        return box;
    }

    /** Keeps a scene's stylesheets in step with the switch. */
    static void attach(Scene scene) {
        String css = darkSheet();
        Runnable apply = () -> {
            scene.getStylesheets().remove(css);
            if (DARK.get()) {
                scene.getStylesheets().add(css);
            }
        };
        apply.run();
        ChangeListener<Boolean> listener = (obs, was, now) -> apply.run();
        // the scene holds the listener, the property holds it weakly: a closed window does not stay alive
        scene.getProperties().put("theme-listener", listener);
        DARK.addListener(new WeakChangeListener<>(listener));
    }

    private static String darkSheet() {
        URL url = Theme.class.getResource(DARK_CSS);
        if (url == null) {
            throw new IllegalStateException("missing " + DARK_CSS);
        }
        return url.toExternalForm();
    }

    // ---- colours that code picks itself ---------------------------------------------------

    /** Text-like colour for things drawn in code on the page or a card. */
    static Color ink() {
        return isDark() ? Color.web("#F2EEE8") : Color.web("#1B1A18");
    }

    /** Colour for a glyph on a button that is filled with {@link #ink()}. */
    static Color onInk() {
        return isDark() ? Color.web("#161513") : Color.WHITE;
    }

    /** The darker red used to mark the running session's dot. */
    static Color warn() {
        return isDark() ? Color.web("#FF9D84") : Color.web("#8E2A15");
    }
}
