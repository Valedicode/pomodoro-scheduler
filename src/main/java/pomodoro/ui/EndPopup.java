package pomodoro.ui;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import pomodoro.timer.PomodoroTimer.State;

/**
 * What the pop-up window says when a block runs out while the app is not being looked at: what ended,
 * what is next, and the same choices as the break prompt. It goes away once the block is answered,
 * here or in the app. The window itself belongs to the caller, which is told when to show and hide it.
 */
final class EndPopup {
    static final double WIDTH = 360;

    private final DayState state;
    private final Consumer<Boolean> window;
    private final VBox root = new VBox(12);
    private final Label title = new Label();
    private final Label message = new Label();
    private final Button start = new Button();
    private final HBox extend = new HBox(8);
    private final Timeline refresher;       // the text changes with time, e.g. when a meal is over
    private final CelebrationView celebration = new CelebrationView(true);
    private DayState.Celebration pending;   // a celebration that came while nobody was looking at the app
    private State lastState;
    private boolean open;

    EndPopup(DayState state, BooleanSupplier appFocused, Runnable onOpenApp, Consumer<Boolean> window) {
        this.state = state;
        this.window = window;

        title.getStyleClass().add("prompt-title");
        title.setWrapText(true);
        message.getStyleClass().add("row-label");
        message.setWrapText(true);
        message.setMinHeight(Region.USE_PREF_SIZE);

        start.getStyleClass().add("primary");
        start.setId("popup-start");
        start.setMaxWidth(Double.MAX_VALUE);
        start.setOnAction(e -> act(() -> state.timer().start()));

        for (int minutes : new int[] {5, 10}) {
            Button b = new Button();
            b.getStyleClass().add("outline");
            b.setId("popup-extend-" + minutes);
            b.setUserData(minutes);
            b.setOnAction(e -> act(() -> state.timer().extend(minutes)));
            extend.getChildren().add(b);
        }
        extend.setAlignment(Pos.CENTER);

        Button openApp = new Button("Open app");
        openApp.getStyleClass().add("link");
        openApp.setId("popup-open");
        openApp.setOnAction(e -> {
            close();
            onOpenApp.run();
        });

        // the celebration plays here, above the choices: the app's own one is behind this window, or not on screen
        celebration.getStyleClass().add("celebration-inline");
        celebration.visibleProperty().addListener((obs, was, shown) -> {
            if (!shown && open) {
                window.accept(true);           // fit the window again now the celebration has gone
            }
        });
        root.getChildren().addAll(celebration, title, message, start, extend, openApp);
        root.setAlignment(Pos.TOP_CENTER);
        root.setPadding(new Insets(20));
        root.setPrefWidth(WIDTH);

        refresher = new Timeline(new KeyFrame(Duration.millis(500), e -> refresh()));
        refresher.setCycleCount(Animation.INDEFINITE);

        // the day celebrates before this listener hears that the block ran out, so keep it for the pop-up
        state.addOnCelebrate(c -> pending = c);
        lastState = state.timer().state();
        state.timer().addListener(() -> {
            State now = state.timer().state();
            if (now != State.PROMPT) {
                close();
            } else if (lastState != State.PROMPT && !appFocused.getAsBoolean()) {
                open = true;
                refresh();
                if (pending != null) {
                    celebration.play(pending);
                }
                refresher.play();
                window.accept(true);
            }
            pending = null;
            lastState = now;
        });
    }

    VBox root() {
        return root;
    }

    /** Hides the pop-up, if it is up. The break prompt in the app stays as it was. */
    void close() {
        if (!open) {
            return;
        }
        open = false;
        refresher.stop();
        celebration.close();
        window.accept(false);
    }

    private void act(Runnable action) {
        action.run();
        refresh();
    }

    private void refresh() {
        DayState.Prompt p = state.prompt();
        if (p == null) {
            close();
            return;
        }
        title.setText(p.title());
        message.setText(p.message() + (p.extendNote() == null ? "" : " " + p.extendNote()));
        boolean startable = p.startLabel() != null;
        start.setVisible(startable);
        start.setManaged(startable);
        start.setText(startable ? p.startLabel() : "");
        start.setDisable(p.startDisabled());
        for (javafx.scene.Node n : extend.getChildren()) {
            int minutes = (int) n.getUserData();
            ((Button) n).setText((p.runsInto(minutes) ? "⚠ +" : "+") + minutes + " min");
        }
    }
}
