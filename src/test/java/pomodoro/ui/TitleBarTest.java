package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

class TitleBarTest {

    @Test
    void windowsColoursAreWrittenBlueGreenRed() {
        assertEquals(0x00F2F5F6, TitleBar.colorRef(Color.web("#F6F5F2")));
        assertEquals(0x00131516, TitleBar.colorRef(Color.web("#161513")));
    }

    /** Needs Windows 11 and a display: the real window manager has to accept the colour. */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void aShownWindowTakesTheColour() {
        Fx.start();
        String title = "title-bar-test";
        Stage stage = Fx.call(() -> {
            Stage s = new Stage();
            s.setTitle(title);
            s.setScene(new Scene(new Region(), 200, 100));
            s.show();
            return s;
        });
        try {
            assertEquals(1, (int) Fx.call(() -> TitleBar.paint(title, true)));
            assertEquals(1, (int) Fx.call(() -> TitleBar.paint(title, false)));
        } finally {
            Fx.run(stage::close);
        }
    }
}
