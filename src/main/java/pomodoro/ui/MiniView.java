package pomodoro.ui;

import javafx.animation.Animation;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * The timer in a small window that stays on top of other apps: phase, time left, start/pause and
 * skip, and when a block runs out, the break prompt's choices. The full day screen is one click away.
 */
final class MiniView {
    static final double MIN_WIDTH = 220;
    private static final Color RED = Color.web("#B93A22");
    private static final Color GREEN = Color.web("#1F7A68");

    private final DayState state;
    private final VBox root = new VBox(10);                 // the content
    private final StackPane frame = new StackPane(root);
    private final CelebrationView celebration = new CelebrationView(true);
    private final java.util.function.Consumer<DayState.Celebration> celebrationListener = c -> celebration.play(c);
    private final Timeline ticker;

    private final Circle dot = new Circle(5);
    private final Label phase = new Label();
    private final Label session = new Label();
    private final Label time = new Label();
    private final Label sub = new Label();
    private final Label message = new Label();
    private final Button toggle = new Button();
    private final Button skip = new Button();
    private final Button finish = new Button("Finish early");
    private boolean finishShown;
    private final HBox extend = new HBox(8);
    private boolean promptShown;
    private final ChangeListener<Boolean> themeListener = (obs, was, now) -> refresh();
    private Runnable onPrompt = () -> {};
    private Runnable onResize = () -> {};

    MiniView(DayState state, Runnable onExpand) {
        this.state = state;

        phase.getStyleClass().add("row-label");
        session.getStyleClass().add("muted");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox head = new HBox(8, dot, phase, gap, session);
        head.setAlignment(Pos.CENTER_LEFT);

        time.getStyleClass().add("mini-time");
        time.setAccessibleText("Time left");
        sub.getStyleClass().add("muted");
        sub.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        message.getStyleClass().add("row-label");
        message.setWrapText(true);
        message.setMinHeight(Region.USE_PREF_SIZE);

        toggle.getStyleClass().add("primary");
        toggle.setId("mini-toggle");
        toggle.setPrefHeight(44);
        toggle.setStyle("-fx-padding: 0 12 0 12;");      // tighter, so "Start break" fits at the smallest width
        toggle.setMaxWidth(Double.MAX_VALUE);
        toggle.setOnAction(e -> act(state::toggle));
        HBox.setHgrow(toggle, Priority.ALWAYS);
        skip.getStyleClass().add("round");
        skip.setId("mini-skip");
        skip.setAccessibleText("Skip this block");
        skip.setGraphic(Icons.ink("skip", 18));
        skip.setOnAction(e -> act(state::skip));
        skip.setTooltip(new javafx.scene.control.Tooltip("Skip: drops this block, it does not count"));
        finish.getStyleClass().add("link");
        finish.setId("mini-finish");
        finish.setTooltip(new javafx.scene.control.Tooltip("Count this block as done now, at the time it ran"));
        finish.setOnAction(e -> act(state::finishEarly));
        HBox controls = new HBox(8, toggle, skip);
        controls.setAlignment(Pos.CENTER);

        for (int minutes : new int[] {5, 10}) {
            Button b = new Button("+" + minutes + " min");
            b.getStyleClass().add("outline");
            b.setId("mini-extend-" + minutes);
            b.setOnAction(e -> act(() -> state.timer().extend(minutes)));
            extend.getChildren().add(b);
        }
        extend.setAlignment(Pos.CENTER);

        Button expand = new Button("Open full day");
        expand.getStyleClass().add("link");
        expand.setId("mini-expand");
        expand.setOnAction(e -> onExpand.run());

        VBox centre = new VBox(2, time, sub);
        centre.setAlignment(Pos.CENTER);
        // the celebration sits in the prompt, right above its message, instead of over the window
        celebration.getStyleClass().add("celebration-inline");
        celebration.visibleProperty().addListener((obs, was, shown) -> onResize.run());
        root.getChildren().addAll(head, centre, celebration, message, controls, finish, extend, expand);
        root.setAlignment(Pos.TOP_CENTER);
        root.setPadding(new Insets(16));
        root.setPrefWidth(320);
        root.setMinWidth(200);
        // before the first layout the width is 0: fall back to the default width instead of a negative or tiny one
        message.maxWidthProperty().bind(Bindings.createDoubleBinding(
                () -> usableWidth() - 32, root.widthProperty()));
        // the time grows and shrinks with the window width; width only, so the height it needs never depends on the height
        time.styleProperty().bind(Bindings.createStringBinding(
                () -> "-fx-font-size: " + Math.round(Math.max(30, Math.min(110, usableWidth() / 6.5))) + "px;",
                root.widthProperty()));

        state.addOnCelebrate(celebrationListener);
        Shortcuts.spaceToggles(frame, () -> act(state::toggle));
        Theme.darkProperty().addListener(new WeakChangeListener<>(themeListener));
        state.timer().addListener(this::refresh);
        ticker = new Timeline(new KeyFrame(Duration.millis(250), e -> {
            state.timer().tick();
            refresh();
        }));
        ticker.setCycleCount(Animation.INDEFINITE);
        ticker.play();
        refresh();
    }

    StackPane root() {
        return frame;
    }

    private double usableWidth() {
        return root.getWidth() > 0 ? root.getWidth() : root.getPrefWidth();
    }

    /**
     * Sets a stage up as the mini window: small, always on top, and resizable by its edges and corners.
     * It cannot be made smaller than its content needs, and it grows when the break prompt opens.
     */
    void configure(Stage stage) {
        stage.setTitle("pomo/day");
        stage.setAlwaysOnTop(true);
        stage.setResizable(true);
        stage.setMinWidth(MIN_WIDTH);
        Scene scene = new Scene(frame);
        scene.getStylesheets().add(App.class.getResource(App.STYLESHEET).toExternalForm());
        Theme.attach(scene);
        stage.setScene(scene);
        onPrompt(stage::toFront);
        onResize(() -> fitHeight(stage));
        scene.widthProperty().addListener((obs, was, now) -> fitHeight(stage));
        stage.setOnShown(e -> fitHeight(stage));
    }

    private void fitHeight(Stage stage) {
        Platform.runLater(() -> {
            Scene scene = stage.getScene();
            if (scene == null || Double.isNaN(stage.getHeight())) {
                return;
            }
            double needed = root.prefHeight(scene.getWidth()) + (stage.getHeight() - scene.getHeight());
            stage.setMinHeight(needed);
            if (stage.getHeight() < needed) {
                stage.setHeight(needed);
            }
        });
    }

    void dispose() {
        ticker.stop();
        state.removeOnCelebrate(celebrationListener);
        celebration.close();
    }

    /** Called when the prompt opens, so the window can come to the front. */
    void onPrompt(Runnable r) {
        onPrompt = r;
    }

    /** Called when the prompt opens or closes, since the window gets taller or shorter. */
    void onResize(Runnable r) {
        onResize = r;
    }

    private void act(Runnable action) {
        action.run();
        refresh();
    }

    private void refresh() {
        Color color = switch (state.phase()) {
            case FOCUS -> RED;
            case BREAK -> GREEN;
            case DONE -> Theme.ink();
        };
        dot.setFill(color);
        phase.setText(state.phaseLabel());
        session.setText(state.sessionLabel(state.timer().plan()));
        time.setText(state.timeText());
        sub.setText(state.ringSub());

        DayState.Prompt p = state.prompt();
        boolean prompting = p != null;
        message.setText(prompting ? p.title() + ". " + p.message() + (p.extendNote() == null ? "" : " " + p.extendNote()) : "");
        setShown(message, prompting);
        setShown(extend, prompting);
        for (javafx.scene.Node n : extend.getChildren()) {
            Button b = (Button) n;
            int minutes = Integer.parseInt(b.getId().substring("mini-extend-".length()));
            b.setText((prompting && p.runsInto(minutes) ? "⚠ +" : "+") + minutes + " min");
        }
        toggle.setText(prompting && p.startLabel() != null ? p.startLabel() : state.toggleLabel());
        toggle.setGraphic(Icons.of(state.running() ? "pause" : "play", Theme.onInk(), 16));
        skip.setDisable(state.timer().isDayOver());
        toggle.setDisable(state.waiting());
        boolean inBlock = state.running() || state.timer().state() == pomodoro.timer.PomodoroTimer.State.PAUSED;
        setShown(finish, inBlock);
        if (inBlock != finishShown) {
            finishShown = inBlock;
            onResize.run();
        }
        if (prompting != promptShown) {
            promptShown = prompting;
            if (prompting) {
                onPrompt.run();
            }
            onResize.run();
        }
    }

    private static void setShown(javafx.scene.Node n, boolean shown) {
        n.setVisible(shown);
        n.setManaged(shown);
    }
}
