package pomodoro.ui;

import javafx.scene.Node;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

/** Keyboard shortcuts shared by the day screen and the mini timer. */
final class Shortcuts {
    private Shortcuts() {}

    /**
     * Space does what the main timer button does (start, pause, resume), except while typing in a
     * text field. It is handled before the focused control sees it, so Space does not also press
     * whichever button was clicked last; Enter still presses buttons.
     */
    static void spaceToggles(Node root, Runnable toggle) {
        root.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.SPACE && !e.isControlDown() && !e.isAltDown() && !e.isMetaDown()
                    && !typing(root)) {
                toggle.run();
                e.consume();
            }
        });
    }

    private static boolean typing(Node root) {
        return root.getScene() != null && root.getScene().getFocusOwner() instanceof TextInputControl;
    }
}
