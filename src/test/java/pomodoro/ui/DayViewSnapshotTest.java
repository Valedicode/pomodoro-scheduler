package pomodoro.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import pomodoro.core.DayConfig;
import pomodoro.core.Minutes;
import pomodoro.session.InMemorySessionStore;

/**
 * Developer tool, not a check: draws the day screen to a PNG, mid-way through a session (and, with
 * {@code -Dui.snapshot.prompt=true}, with the break prompt open). Needs a display. Run with
 * {@code mvn test -Dtest=DayViewSnapshotTest -Dui.snapshot=out.png}.
 */
@EnabledIfSystemProperty(named = "ui.snapshot", matches = ".+")
class DayViewSnapshotTest {

    @Test
    void drawsTheDayScreen() {
        File out = new File(System.getProperty("ui.snapshot"));
        boolean prompt = Boolean.getBoolean("ui.snapshot.prompt");
        Fx.start();
        Fx.run(Fonts::load);
        Fx.run(() -> {
            Theme.setDark(Boolean.getBoolean("ui.snapshot.dark"));
            int[] seconds = {Minutes.parse("08:25") * 60};
            DayState day = new DayState(DayConfig.defaults(), () -> seconds[0], new InMemorySessionStore());
            day.setTopic(1, "Linear algebra");
            day.timer().start();
            seconds[0] += prompt ? 50 * 60 : 18 * 60 + 12;
            day.timer().tick();
            boolean mini = Boolean.getBoolean("ui.snapshot.mini");
            MiniView miniView = mini ? new MiniView(day, () -> {}) : null;
            DayView view = new DayView(day, () -> {}, () -> {});
            javafx.scene.layout.Region shown = mini ? miniView.root() : view.root();
            Scene scene = mini ? new Scene(shown, Integer.getInteger("ui.snapshot.width", -1), -1)
                    : new Scene(shown, 1280, Integer.getInteger("ui.snapshot.height", 1000));
            scene.getStylesheets().add(App.class.getResource(App.STYLESHEET).toExternalForm());
            Theme.attach(scene);
            view.root().applyCss();
            view.root().layout();
            if (Boolean.getBoolean("ui.snapshot.edit")) {          // the editor card, opened on session 3
                int start = day.timer().plan().queue().stream().filter(x -> x.session() == 3).findFirst().orElseThrow().start();
                ((javafx.scene.control.Button) view.root().lookup("#edit-focus-" + start)).fire();
                view.root().applyCss();
                view.root().layout();
            }
            if (Boolean.getBoolean("ui.snapshot.celebrate")) {      // Pomo mid-bounce, the box mostly typed
                boolean dayDone = Boolean.getBoolean("ui.snapshot.celebrate.day");
                CelebrationView celebration = (CelebrationView) view.root().lookup("#celebration");
                celebration.play(dayDone
                        ? new DayState.Celebration(DayState.CelebrationKind.DAY, "What a day!",
                                "Pomo evolved! 8 sessions and 6 h 40 min of focus.")
                        : new DayState.Celebration(DayState.CelebrationKind.SESSION, "Session 1 complete!",
                                "Pomo gained 50 min of focus! 1 of 6 core sessions done."));
                celebration.jumpTo(javafx.util.Duration.millis(1300));
                view.root().applyCss();
                view.root().layout();
            }
            WritableImage image = scene.snapshot(null);
            BufferedImage buffered = new BufferedImage((int) image.getWidth(), (int) image.getHeight(),
                    BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < buffered.getHeight(); y++) {
                for (int x = 0; x < buffered.getWidth(); x++) {
                    buffered.setRGB(x, y, image.getPixelReader().getArgb(x, y));
                }
            }
            try {
                ImageIO.write(buffered, "png", out);
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            view.dispose();
        });
        assertTrue(out.length() > 0);
    }
}
