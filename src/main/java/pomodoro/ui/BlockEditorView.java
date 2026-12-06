package pomodoro.ui;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import pomodoro.core.Block;
import pomodoro.core.BlockKind;
import pomodoro.core.DayAdjustments;
import pomodoro.core.FixedEvent;
import pomodoro.core.Minutes;

/**
 * The card that opens from the timetable to change one block by hand. A session that has not started
 * gets its own length, for example a shorter one that fits a gap the usual one does not. A one-off
 * event gets a new name, start and length, or is removed. Every change goes through {@link DayState},
 * so the rest of the day re-flows like with any other adjustment.
 */
final class BlockEditorView extends StackPane {
    private static final List<Integer> QUICK = List.of(15, 25, 35, 45);

    private final DayState state;
    private final Consumer<Runnable> act;
    private final VBox card = new VBox(16);

    BlockEditorView(DayState state, Consumer<Runnable> act) {
        this.state = state;
        this.act = act;
        getStyleClass().add("scrim");
        setId("block-editor");
        card.getStyleClass().add("prompt-card");
        card.setMaxWidth(460);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setPadding(new Insets(32));
        getChildren().add(card);
        StackPane.setAlignment(card, Pos.CENTER);
        close();
    }

    /** Opens the editor for a block; blocks that cannot be edited are ignored. */
    void open(Block block) {
        card.getChildren().clear();
        if (block.kind() == BlockKind.FOCUS) {
            sessionForm(block);
        } else if (block.kind() == BlockKind.EVENT) {
            Optional<FixedEvent> event = state.adjustments().events().stream()
                    .filter(e -> e.name().equals(block.title()) && e.start() == block.start() && e.end() == block.end())
                    .findFirst();
            if (event.isEmpty()) {
                return;
            }
            eventForm(event.get());
        } else {
            return;
        }
        setVisible(true);
        setManaged(true);
    }

    void close() {
        setVisible(false);
        setManaged(false);
    }

    boolean isOpen() {
        return isVisible();
    }

    // ---- a session -----------------------------------------------------------------------

    private void sessionForm(Block block) {
        int usual = state.usualFocus();
        int[] length = {block.duration()};

        Label title = heading("Edit session " + block.session());
        Label hint = new Label("Make this session shorter (or longer) than the usual " + usual
                + " min, for example to fill the gap before a meal. The rest of the day re-flows around it.");
        hint.getStyleClass().add("muted");
        hint.setWrapText(true);

        MinutesField field = new MinutesField(length[0], DayAdjustments.MIN_SESSION, "Session length in minutes",
                v -> length[0] = Math.min(DayAdjustments.MAX_SESSION, v));
        field.setId("edit-length");
        field.setPrefWidth(140);
        field.setMaxWidth(140);

        FlowPane quick = new FlowPane(8, 8);
        for (int minutes : QUICK) {
            Button b = new Button(minutes + " min");
            b.getStyleClass().add("outline");
            b.setId("edit-quick-" + minutes);
            b.setOnAction(e -> {
                length[0] = minutes;
                field.set(minutes);
            });
            quick.getChildren().add(b);
        }
        int gap = state.gapFrom(block);
        if (gap > 0 && !QUICK.contains(gap)) {
            Button fill = new Button("Fill gap · " + gap + " min");
            fill.getStyleClass().add("outline");
            fill.setId("edit-fill");
            fill.setOnAction(e -> {
                length[0] = gap;
                field.set(gap);
            });
            quick.getChildren().add(fill);
        }
        Button usualButton = new Button("Usual · " + usual + " min");
        usualButton.getStyleClass().add("outline");
        usualButton.setId("edit-usual");
        usualButton.setOnAction(e -> {
            length[0] = usual;
            field.set(usual);
        });
        quick.getChildren().add(usualButton);

        Button save = primary("Save", "edit-save", () -> {
            field.fireEvent(new javafx.event.ActionEvent());          // pick up a number typed but not confirmed
            act.accept(() -> state.setSessionLength(block.session(), length[0]));
            close();
        });
        card.getChildren().addAll(title, hint, field, quick, save, cancel());
    }

    // ---- an event ------------------------------------------------------------------------

    private void eventForm(FixedEvent event) {
        int[] start = {event.start()};
        int[] length = {event.end() - event.start()};

        Label title = heading("Edit event");
        TextField name = new TextField(event.name());
        name.getStyleClass().add("field");
        name.setId("edit-name");
        name.setAccessibleText("Event name");
        TimeField at = new TimeField(start[0], "Event start", m -> start[0] = m);
        at.setId("edit-start");
        at.setPrefWidth(110);
        MinutesField len = new MinutesField(length[0], 15, "Event length in minutes", m -> length[0] = m);
        len.setId("edit-event-length");
        len.setPrefWidth(130);
        HBox row = new HBox(8, at, len);
        row.setAlignment(Pos.CENTER_LEFT);
        Label when = new Label("Now " + Minutes.format(event.start()) + " to " + Minutes.format(event.end()));
        when.getStyleClass().add("muted");

        Button save = primary("Save", "edit-save", () -> {
            at.fireEvent(new javafx.event.ActionEvent());
            len.fireEvent(new javafx.event.ActionEvent());
            act.accept(() -> state.updateEvent(event.id(), name.getText(), start[0], length[0]));
            close();
        });
        Button remove = new Button("Remove event");
        remove.getStyleClass().add("outline");
        remove.setId("edit-remove");
        remove.setOnAction(e -> {
            act.accept(() -> state.removeEvent(event.id()));
            close();
        });
        card.getChildren().addAll(title, when, name, row, save, remove, cancel());
    }

    // ---- bits ----------------------------------------------------------------------------

    private static Label heading(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("prompt-title");
        l.setWrapText(true);
        return l;
    }

    private static Button primary(String text, String id, Runnable onAction) {
        Button b = new Button(text);
        b.getStyleClass().add("primary");
        b.setId(id);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setOnAction(e -> onAction.run());
        return b;
    }

    private Button cancel() {
        Button b = new Button("Cancel");
        b.getStyleClass().add("link");
        b.setId("edit-cancel");
        b.setOnAction(e -> close());
        return b;
    }
}
