package pomodoro.ui;

import java.util.List;
import java.util.function.IntConsumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * The prompt that opens when a block runs out. The user starts what comes next, or adds minutes to
 * the block that just ended (a few quick amounts, or any number). "Not now" closes it; the main
 * Start button on the timer card still works afterwards.
 *
 * <p>A finished session is celebrated in the same card, above the choices: the celebration and the
 * prompt come at the same moment, so they are one thing instead of two layers fighting for the spot.
 */
final class BreakPromptView extends StackPane {
    private static final List<Integer> QUICK = List.of(5, 10, 15);

    private final Label title = new Label();
    private final Label message = new Label();
    private final Label extendLabel = new Label();
    private final Label warning = new Label();
    private final java.util.Map<Integer, Button> quickButtons = new java.util.LinkedHashMap<>();
    private final Button primary = new Button();
    private final CelebrationView celebration = new CelebrationView(true);
    private int custom = 5;

    BreakPromptView(Runnable onStart, IntConsumer onExtend, Runnable onDismiss) {
        getStyleClass().add("scrim");
        setId("break-prompt");

        title.getStyleClass().add("prompt-title");
        title.setWrapText(true);
        message.getStyleClass().add("hero-text");
        message.setWrapText(true);

        primary.getStyleClass().add("primary");
        primary.setId("prompt-start");
        primary.setMaxWidth(Double.MAX_VALUE);
        primary.setOnAction(e -> {
            if (primary.getUserData() == null) {
                onDismiss.run();
            } else {
                onStart.run();
            }
        });

        extendLabel.getStyleClass().add("muted");
        warning.getStyleClass().add("problem");
        warning.setId("prompt-extend-warning");
        warning.setWrapText(true);
        warning.setMinHeight(Region.USE_PREF_SIZE);
        FlowPane quick = new FlowPane(8, 8);
        for (int minutes : QUICK) {
            Button b = new Button("+" + minutes + " min");
            b.getStyleClass().add("outline");
            b.setId("prompt-extend-" + minutes);
            b.setOnAction(e -> onExtend.accept(minutes));
            quickButtons.put(minutes, b);
            quick.getChildren().add(b);
        }

        MinutesField other = new MinutesField(custom, 1, "Minutes to add", v -> custom = v);
        other.setPrefWidth(120);
        other.setMaxWidth(120);
        Button add = new Button("Add");
        add.getStyleClass().add("outline");
        add.setId("prompt-extend-custom");
        add.setOnAction(e -> onExtend.accept(custom));
        HBox otherRow = new HBox(8, other, add);
        otherRow.setAlignment(Pos.CENTER_LEFT);

        Button later = new Button("Not now");
        later.getStyleClass().add("link");
        later.setId("prompt-dismiss");
        later.setOnAction(e -> onDismiss.run());

        celebration.getStyleClass().add("celebration-inline");
        VBox card = new VBox(16, celebration, title, message, primary, new Region(), extendLabel, quick, otherRow, warning, later);
        card.getStyleClass().add("prompt-card");
        card.setMaxWidth(460);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setPadding(new Insets(32));
        VBox.setMargin(later, new Insets(4, 0, 0, -12));
        getChildren().add(card);
        StackPane.setAlignment(card, Pos.CENTER);

        setVisible(false);
        setManaged(false);
    }

    void show(DayState.Prompt p) {
        title.setText(p.title());
        message.setText(p.message());
        boolean hasNext = p.startLabel() != null;
        primary.setText(hasNext ? p.startLabel() : "Close");
        primary.setUserData(hasNext ? "start" : null);
        primary.setDisable(p.startDisabled());
        extendLabel.setText("Need more time? Add minutes to this " + p.extendWhat() + ".");
        warning.setText(p.extendNote() == null ? "" : p.extendNote());
        warning.setVisible(p.extendNote() != null);
        warning.setManaged(p.extendNote() != null);
        quickButtons.forEach((minutes, b) -> b.setText((p.runsInto(minutes) ? "⚠ +" : "+") + minutes + " min"));
        if (!isVisible()) {
            setVisible(true);
            setManaged(true);
            primary.setDefaultButton(true);
        }
    }

    /** Plays a celebration at the top of the card; it shows with the prompt that opens at the same moment. */
    void celebrate(DayState.Celebration c) {
        celebration.play(c);
    }

    CelebrationView celebration() {
        return celebration;
    }

    void hide() {
        celebration.close();
        if (isVisible()) {
            primary.setDefaultButton(false);
            setVisible(false);
            setManaged(false);
        }
    }
}
