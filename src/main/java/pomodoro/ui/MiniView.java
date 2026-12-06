package pomodoro.ui;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/**
 * The timer in a small window that stays on top of other apps: phase, time left, start/pause and
 * skip, and when a block runs out, the break prompt's choices. The full day screen is one click away.
 */
final class MiniView {
    private static final Color RED = Color.web("#B93A22");
    private static final Color GREEN = Color.web("#1F7A68");
    private static final Color INK = Color.web("#1B1A18");

    private final DayState state;
    private final VBox root = new VBox(10);
    private final Timeline ticker;

    private final Circle dot = new Circle(5);
    private final Label phase = new Label();
    private final Label session = new Label();
    private final Label time = new Label();
    private final Label sub = new Label();
    private final Label message = new Label();
    private final Button toggle = new Button();
    private final Button skip = new Button();
    private final HBox extend = new HBox(8);
    private boolean promptShown;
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
        message.getStyleClass().add("row-label");
        message.setWrapText(true);
        message.setMinHeight(Region.USE_PREF_SIZE);
        message.setMaxWidth(288);

        toggle.getStyleClass().add("primary");
        toggle.setId("mini-toggle");
        toggle.setPrefHeight(44);
        toggle.setMaxWidth(Double.MAX_VALUE);
        toggle.setOnAction(e -> act(state::toggle));
        HBox.setHgrow(toggle, Priority.ALWAYS);
        skip.getStyleClass().add("round");
        skip.setId("mini-skip");
        skip.setAccessibleText("Skip this block");
        skip.setGraphic(Icons.of("skip", INK, 18));
        skip.setOnAction(e -> act(state::skip));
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
        root.getChildren().addAll(head, centre, message, controls, extend, expand);
        root.setAlignment(Pos.TOP_CENTER);
        root.setPadding(new Insets(16));
        root.setPrefWidth(320);
        root.setMinWidth(320);

        Shortcuts.spaceToggles(root, () -> act(state::toggle));
        state.timer().addListener(this::refresh);
        ticker = new Timeline(new KeyFrame(Duration.millis(250), e -> {
            state.timer().tick();
            refresh();
        }));
        ticker.setCycleCount(Animation.INDEFINITE);
        ticker.play();
        refresh();
    }

    VBox root() {
        return root;
    }

    void dispose() {
        ticker.stop();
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
            case DONE -> INK;
        };
        dot.setFill(color);
        phase.setText(state.phaseLabel());
        session.setText(state.sessionLabel(state.timer().plan()));
        time.setText(state.timeText());
        sub.setText(state.ringSub());

        DayState.Prompt p = state.prompt();
        boolean prompting = p != null;
        message.setText(prompting ? p.title() + ". " + p.message() : "");
        setShown(message, prompting);
        setShown(extend, prompting);
        toggle.setText(prompting && p.startLabel() != null ? p.startLabel() : state.toggleLabel());
        toggle.setGraphic(Icons.of(state.running() ? "pause" : "play", Color.WHITE, 16));
        skip.setDisable(state.timer().isDayOver());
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
