package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import pomodoro.core.DayConfig;

/**
 * Developer tool, not a check: draws the setup screen to a PNG so its look can be reviewed without
 * opening the app. Needs a display. Run with {@code mvn test -Dtest=SetupViewSnapshotTest -Dui.snapshot=out.png}.
 */
@EnabledIfSystemProperty(named = "ui.snapshot", matches = ".+")
class SetupViewSnapshotTest {

    @Test
    void drawsTheSetupScreen() throws Exception {
        File out = new File(System.getProperty("ui.snapshot"));
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException alreadyStarted) {
            // the toolkit is already running
        }

        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                Fonts.load();
                Theme.setDark(Boolean.getBoolean("ui.snapshot.dark"));
                // -Dui.snapshot.update=true draws it as opened from a running day: update or new schedule
                SetupView view = Boolean.getBoolean("ui.snapshot.update")
                        ? new SetupView(SetupForm.from(DayConfig.defaults()), config -> {}, config -> {})
                        : new SetupView(SetupForm.from(DayConfig.defaults()), config -> {});
                Scene scene = new Scene(view.root(), 1240, 2450);
                scene.getStylesheets().add(App.class.getResource(App.STYLESHEET).toExternalForm());
            Theme.attach(scene);
                view.root().applyCss();
                view.root().layout();
                WritableImage image = scene.snapshot(null);
                BufferedImage buffered = new BufferedImage((int) image.getWidth(), (int) image.getHeight(),
                        BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < buffered.getHeight(); y++) {
                    for (int x = 0; x < buffered.getWidth(); x++) {
                        buffered.setRGB(x, y, image.getPixelReader().getArgb(x, y));
                    }
                }
                ImageIO.write(buffered, "png", out);
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get(30, TimeUnit.SECONDS);
        assertTrue(out.length() > 0);
    }
}
