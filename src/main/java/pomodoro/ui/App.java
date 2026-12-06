package pomodoro.ui;

import java.time.LocalTime;
import javafx.application.Application;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import pomodoro.core.DayConfig;
import pomodoro.session.InMemorySessionStore;
import pomodoro.timer.TimeSource;

public final class App extends Application {
    static final String STYLESHEET = "/pomodoro/ui/app.css";

    private final SetupForm form = SetupForm.defaults();
    private Scene scene;
    private DayView dayView;
    private DayState day;
    private Stage stage;
    private Stage miniStage;
    private MiniView miniView;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        Fonts.load();
        // fit the screen: a fixed 1280 x 900 window pushes its title bar and close button off smaller or scaled displays
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1280, screen.getWidth() * 0.9);
        double height = Math.min(900, screen.getHeight() * 0.85);
        scene = new Scene(new Region(), width, height);
        scene.getStylesheets().add(App.class.getResource(STYLESHEET).toExternalForm());
        showSetup();
        stage.setTitle("pomo/day");
        stage.setMinWidth(Math.min(980, width));
        stage.setMinHeight(Math.min(560, height));
        stage.setScene(scene);
        stage.setX(screen.getMinX() + (screen.getWidth() - width) / 2);
        stage.setY(screen.getMinY() + (screen.getHeight() - height) / 2);
        stage.show();
    }

    @Override
    public void stop() {
        stopDayView();
    }

    private void showSetup() {
        stopDayView();
        scene.setRoot(new SetupView(form, this::showDay).root());
    }

    private void showDay(DayConfig config) {
        day = new DayState(config, timeSource(), new InMemorySessionStore());
        day.setOnBlockEnd(Chime::play);
        dayView = new DayView(day, this::showSetup, this::showMini);
        scene.setRoot(dayView.root());
    }

    /** Swaps the big window for a small one that stays on top. Closing it brings the big one back. */
    private void showMini() {
        miniView = new MiniView(day, this::showFull);
        miniStage = new Stage(StageStyle.UTILITY);
        miniStage.setTitle("pomo/day");
        miniStage.setAlwaysOnTop(true);
        miniStage.setResizable(false);
        Scene miniScene = new Scene(miniView.root());
        miniScene.getStylesheets().add(App.class.getResource(STYLESHEET).toExternalForm());
        miniStage.setScene(miniScene);
        miniView.onPrompt(miniStage::toFront);
        miniView.onResize(() -> javafx.application.Platform.runLater(miniStage::sizeToScene));
        miniStage.setOnHidden(e -> showFull());
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        miniStage.setX(screen.getMaxX() - 320 - 24);
        miniStage.setY(screen.getMinY() + 24);
        miniStage.show();
        stage.hide();
    }

    private void showFull() {
        if (miniStage == null) {
            return;
        }
        Stage closing = miniStage;
        miniStage = null;
        miniView.dispose();
        miniView = null;
        stage.show();
        closing.hide();
    }

    private void stopDayView() {
        if (miniView != null) {
            miniView.dispose();
        }
        if (dayView != null) {
            dayView.dispose();
            dayView = null;
        }
    }

    /** The real clock, or a faster one for demos: {@code -Dpomodoro.speed=60} makes one second a minute. */
    private static TimeSource timeSource() {
        double speed = Double.parseDouble(System.getProperty("pomodoro.speed", "1"));
        return speed == 1 ? TimeSource.system() : TimeSource.accelerated(LocalTime.now().toSecondOfDay(), speed);
    }
}
