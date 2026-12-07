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
    private EndPopup popup;
    private Stage popupStage;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        Fonts.load();
        Theme.useSystemScheme();
        // fit the screen: a fixed 1280 x 900 window pushes its title bar and close button off smaller or scaled displays
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1280, screen.getWidth() * 0.9);
        double height = Math.min(900, screen.getHeight() * 0.85);
        scene = new Scene(new Region(), width, height);
        scene.getStylesheets().add(App.class.getResource(STYLESHEET).toExternalForm());
        Theme.attach(scene);
        showSetup();
        stage.setTitle("pomo/day");
        stage.getIcons().add(new javafx.scene.image.Image(App.class.getResource("icon.png").toExternalForm()));
        TitleBar.follow(stage);
        stage.setMinWidth(Math.min(980, width));
        stage.setMinHeight(Math.min(560, height));
        stage.setScene(scene);
        stage.setX(screen.getMinX() + (screen.getWidth() - width) / 2);
        stage.setY(screen.getMinY() + (screen.getHeight() - height) / 2);
        // looking at the app means the pop-up has nothing left to say
        stage.focusedProperty().addListener((obs, was, focused) -> {
            if (focused) {
                closePopup();
            }
        });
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
        preparePopup();
    }

    /** The window that pops up over other apps when a block runs out and no pomo/day window has focus. */
    private void preparePopup() {
        popupStage = new Stage(StageStyle.UTILITY);
        popup = new EndPopup(day,
                () -> stage.isFocused() || (miniStage != null && miniStage.isFocused()),
                this::bringAppUp, this::showPopup);
        Scene popupScene = new Scene(popup.root());
        popupScene.getStylesheets().add(App.class.getResource(STYLESHEET).toExternalForm());
        Theme.attach(popupScene);
        popupStage.setScene(popupScene);
        popupStage.setTitle("pomo/day");
        popupStage.setAlwaysOnTop(true);
        popupStage.setResizable(false);
        TitleBar.follow(popupStage);
        popupStage.setOnCloseRequest(e -> closePopup());
    }

    private void showPopup(boolean show) {
        if (!show) {
            popupStage.hide();
            return;
        }
        popupStage.show();
        popupStage.sizeToScene();
        popupStage.centerOnScreen();
        popupStage.toFront();
        popup.root().requestFocus();        // so a Space typed at that moment presses no button
    }

    private void closePopup() {
        if (popup != null) {
            popup.close();
        }
    }

    private void bringAppUp() {
        showFull();
        stage.setIconified(false);
        stage.show();
        stage.toFront();
        stage.requestFocus();
    }

    /** Swaps the big window for a small one that stays on top. Closing it brings the big one back. */
    private void showMini() {
        miniView = new MiniView(day, this::showFull);
        miniStage = new Stage(StageStyle.UTILITY);
        miniView.configure(miniStage);
        TitleBar.follow(miniStage);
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
        closePopup();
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
