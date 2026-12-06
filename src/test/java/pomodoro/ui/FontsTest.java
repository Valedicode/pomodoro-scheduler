package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.scene.text.Font;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The bundled fonts load, so titles and numbers look the same on every machine. Skipped without a display. */
class FontsTest {
    @BeforeAll
    static void toolkit() {
        Fx.start();
    }

    @Test
    void interAndSpaceGroteskAreBundledAndLoad() {
        Fx.run(Fonts::load);

        assertTrue(Fx.call(() -> Font.getFamilies().contains("Inter")));
        assertTrue(Fx.call(() -> Font.getFamilies().contains("Space Grotesk")));
    }
}
