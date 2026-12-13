package pomodoro.ui;

import java.util.List;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import pomodoro.core.Block;
import pomodoro.core.BlockKind;
import pomodoro.core.Minutes;
import pomodoro.core.Plan;
import pomodoro.timer.PomodoroTimer.Status;

/**
 * The day as a column of blocks whose height is their length: 2.2 pixels per minute, from the hour the day starts to
 * 22:00 or further if the day needs it. It redraws only when the plan or a block's status changes.
 */
final class TimetableView extends HBox {
    static final double PX = 2.2;

    private static final Color INK = Color.web("#1B1A18");
    private static final Color WHITE = Color.WHITE;

    /** @param lightText the block is dark, so its text (and the topic field in it) is light */
    private record Tone(String background, Color text, String border, boolean lightText) {
        Tone(String background, Color text, String border) {
            this(background, text, border, text.equals(Color.WHITE));
        }
    }

    private final DayState state;
    private final Pane labels = new Pane();
    private final Pane grid = new Pane();
    private final DoubleProperty progress = new SimpleDoubleProperty();
    private Object drawn;

    private java.util.function.Consumer<Block> onEdit = b -> {};

    private java.util.function.BiConsumer<Block, Block> onSwap = (a, b) -> {};
    private Block dragging;

    /** Called when the user drops one block on another: the first was dragged, the second is where it went. */
    void onSwap(java.util.function.BiConsumer<Block, Block> handler) {
        onSwap = handler;
    }

    /** Called when the user asks to edit a block (an upcoming session or a one-off event). */
    void onEdit(java.util.function.Consumer<Block> handler) {
        onEdit = handler;
    }

    TimetableView(DayState state) {
        super(12);
        this.state = state;
        labels.setMinWidth(44);
        labels.setPrefWidth(44);
        labels.setMaxWidth(44);
        grid.setMinWidth(0);
        HBox.setHgrow(grid, Priority.ALWAYS);
        getChildren().addAll(labels, grid);
    }

    /** Brings the picture up to date. {@code fraction} is how far the running block has come. */
    void update(Plan plan, double fraction) {
        progress.set(fraction);
        List<Status> statuses = plan.blocks().stream().map(state.timer()::status).toList();
        Object signature = List.of(plan.blocks(), statuses, Theme.isDark());
        if (signature.equals(drawn) || typingTopic()) {
            return;     // nothing changed, or redrawing now would take the cursor away from a topic field
        }
        drawn = signature;
        rebuild(plan, statuses);
    }

    private boolean typingTopic() {
        return getScene() != null && getScene().getFocusOwner() instanceof TextArea f
                && f.getStyleClass().contains("topic");
    }

    private void rebuild(Plan plan, List<Status> statuses) {
        List<Integer> shown = new java.util.ArrayList<>();
        for (int i = 0; i < plan.blocks().size(); i++) {
            if (plan.blocks().get(i).duration() > 0) {
                shown.add(i);
            }
        }
        int first = shown.stream().mapToInt(i -> plan.blocks().get(i).start()).min().orElse(7 * 60);
        int last = shown.stream().mapToInt(i -> plan.blocks().get(i).end()).max().orElse(22 * 60);
        int t0 = first / 60 * 60;
        int t1 = Math.max(22 * 60, (last + 59) / 60 * 60);
        double height = (t1 - t0) * PX;
        for (Pane p : List.of(grid, labels)) {
            p.setMinHeight(height);
            p.setPrefHeight(height);
            p.setMaxHeight(height);
            p.getChildren().clear();
        }

        for (int h = t0 / 60; h <= t1 / 60; h++) {
            double y = (h * 60 - t0) * PX;
            Region line = new Region();
            line.getStyleClass().add("hour-line");
            line.setLayoutY(y);
            line.setPrefHeight(1);
            line.prefWidthProperty().bind(grid.widthProperty());
            grid.getChildren().add(line);

            Label label = new Label("%02d:00".formatted(h));
            label.getStyleClass().add("hour-label");
            label.setPrefWidth(44);
            label.setAlignment(Pos.CENTER_RIGHT);
            label.setLayoutY(y - 9);
            labels.getChildren().add(label);
        }

        List<Node> onTop = new java.util.ArrayList<>();
        for (int i : shown) {
            Block b = plan.blocks().get(i);
            Node node = blockNode(b, statuses.get(i), t0);
            grid.getChildren().add(node);
            if (b.kind() == BlockKind.EVENT || statuses.get(i) == Status.ACTIVE) {
                onTop.add(node);
            }
        }
        onTop.forEach(Node::toFront);
    }

    // ---- one block -----------------------------------------------------------------------

    private Node blockNode(Block b, Status status, int t0) {
        Tone tone = tone(b, status, Theme.isDark());
        boolean tall = b.duration() >= 30;
        double radius = tall ? 12 : 8;
        double height = b.duration() * PX - 2;

        StackPane box = new StackPane();
        box.setLayoutY((b.start() - t0) * PX + 1);
        box.setMinHeight(height);
        box.setPrefHeight(height);
        box.setMaxHeight(height);
        box.prefWidthProperty().bind(grid.widthProperty());
        box.setStyle("-fx-background-color: " + tone.background + "; -fx-background-radius: " + radius + ";"
                + (tone.border.isEmpty() ? "" : " -fx-border-radius: " + radius + "; " + tone.border));
        box.setAccessibleText(b.title() + ", " + Minutes.format(b.start()) + " to " + Minutes.format(b.end())
                + (status == Status.TODO ? "" : ", " + status.name().toLowerCase()));

        if (status == Status.ACTIVE) {
            Region fill = new Region();
            fill.setStyle("-fx-background-color: rgba(0,0,0,0.2); -fx-background-radius: " + radius + ";");
            fill.maxWidthProperty().bind(box.widthProperty().multiply(progress));
            fill.setMouseTransparent(true);
            StackPane.setAlignment(fill, Pos.CENTER_LEFT);
            box.getChildren().add(fill);
        }

        Label title = new Label(b.title());
        title.setStyle("-fx-font-weight: bold; -fx-font-size: " + (tall ? 16 : 13) + "px; " + fill(tone.text));

        Node text;
        if (b.kind() == BlockKind.FOCUS) {
            boolean roomy = b.duration() * PX >= 96;
            TextArea topic = topicField(b, tone.lightText, roomy ? topicRows(height) : 1);
            if (roomy) {
                VBox column = new VBox(2, title, sub(b, tone.text));
                VBox.setMargin(topic, new Insets(4, 0, 0, 0));
                column.getChildren().add(topic);
                text = column;
            } else {
                HBox.setHgrow(topic, Priority.ALWAYS);
                HBox row = new HBox(12, title, topic);
                row.setAlignment(Pos.CENTER_LEFT);
                text = row;
            }
        } else if (tall) {
            text = new VBox(2, title, sub(b, tone.text));
        } else {
            text = title;
        }

        Pos align = tall ? Pos.TOP_LEFT : Pos.CENTER_LEFT;
        HBox.setHgrow(text, Priority.ALWAYS);      // the topic field gets all the room the block has
        HBox left = new HBox(10, Icons.of(icon(b.kind()), tone.text, 16), text);
        left.setAlignment(align);
        HBox.setHgrow(left, Priority.ALWAYS);

        HBox right = new HBox(8);
        right.setAlignment(align);
        right.setMinWidth(Region.USE_PREF_SIZE);    // the time and Edit never give way to the topic
        if (status == Status.ACTIVE) {
            Label now = new Label("NOW");
            now.setStyle("-fx-background-color: white; -fx-background-radius: 10; -fx-padding: 3 9 3 9;"
                    + " -fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #1B1A18;");
            right.getChildren().add(now);
        }
        if (status == Status.DONE) {
            right.getChildren().add(Icons.of("check", tone.text, 18));
        }
        boolean editable = b.kind() == BlockKind.EVENT || (b.kind() == BlockKind.FOCUS && status == Status.TODO);
        if (editable) {
            Button edit = new Button("Edit");
            edit.setId("edit-" + b.kind().name().toLowerCase() + "-" + b.start());
            edit.setAccessibleText("Edit " + b.title());
            edit.setStyle("-fx-background-color: transparent; -fx-padding: 0 2 0 2; -fx-underline: true;"
                    + " -fx-cursor: hand; -fx-font-size: 12.5px; " + fill(tone.text));
            edit.setOnAction(e -> onEdit.accept(b));
            right.getChildren().add(edit);
        }
        Label range = new Label(Minutes.format(b.start()) + "–" + Minutes.format(b.end()));
        range.setStyle("-fx-font-size: 12.5px; " + fill(tone.text));
        right.getChildren().add(range);

        HBox content = new HBox(12, left, right);
        content.setAlignment(align);
        content.setPadding(tall ? new Insets(12, 14, 12, 14) : new Insets(0, 12, 0, 12));
        box.getChildren().add(content);
        StackPane.setAlignment(content, align);
        draggable(box, b, radius);
        return box;
    }

    // ---- drag one block onto another to swap them -------------------------------------------

    private void draggable(StackPane box, Block b, double radius) {
        if (!state.canDrag(b)) {
            return;
        }
        box.setCursor(javafx.scene.Cursor.OPEN_HAND);
        box.setAccessibleHelp("Drag onto another block to swap the two");
        box.setOnDragDetected(e -> {
            if (onControl(e.getPickResult().getIntersectedNode(), box)) {
                return;                                  // selecting text in the topic, or pressing Edit
            }
            javafx.scene.input.Dragboard board = box.startDragAndDrop(javafx.scene.input.TransferMode.MOVE);
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(b.title());
            board.setContent(content);
            javafx.scene.SnapshotParameters look = new javafx.scene.SnapshotParameters();
            look.setFill(Color.TRANSPARENT);
            board.setDragView(box.snapshot(look, null), e.getX(), e.getY());
            dragging = b;
            e.consume();
        });
        box.setOnDragDone(e -> dragging = null);

        Region mark = new Region();
        mark.getStyleClass().add("drop-target");
        mark.setStyle("-fx-background-radius: " + radius + "; -fx-border-radius: " + radius + ";");
        mark.setMouseTransparent(true);
        box.setOnDragOver(e -> {
            if (dragging != null && state.canSwap(dragging, b)) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.MOVE);
            }
            e.consume();
        });
        box.setOnDragEntered(e -> {
            if (dragging != null && state.canSwap(dragging, b) && !box.getChildren().contains(mark)) {
                box.getChildren().add(mark);
            }
        });
        box.setOnDragExited(e -> box.getChildren().remove(mark));
        box.setOnDragDropped(e -> {
            Block from = dragging;
            dragging = null;
            boolean ok = from != null && state.canSwap(from, b);
            e.setDropCompleted(ok);
            e.consume();
            if (ok) {
                onSwap.accept(from, b);
            }
        });
    }

    /** True when the press was on the topic field or a button inside the block, not on the block itself. */
    private static boolean onControl(Node node, Node box) {
        for (Node n = node; n != null && n != box; n = n.getParent()) {
            if (n instanceof javafx.scene.control.TextInputControl || n instanceof javafx.scene.control.ButtonBase) {
                return true;
            }
        }
        return false;
    }

    private Label sub(Block b, Color color) {
        StringBuilder s = new StringBuilder(b.duration() + " min");
        if (b.kind() == BlockKind.FOCUS && b.peak()) {
            s.append(" · peak hours");
        }
        if (b.stretch()) {
            s.append(" · stretch");
        }
        if (b.shortened()) {
            s.append(" · short");
        }
        if (b.kind() == BlockKind.LEISURE) {
            s.append(" · flexible");
        }
        Label l = new Label(s.toString());
        l.setStyle("-fx-font-size: 13px; " + fill(color));
        return l;
    }

    /** Height of one line of topic text, and the field's padding and border above and below it. */
    private static final double TOPIC_LINE = 17;
    private static final double TOPIC_PAD = 12;

    /** How many lines of topic fit under the title and length in a block this tall: 1 to 4 (2 in a 50 min block). */
    static int topicRows(double blockHeight) {
        // top padding, title and length, the gap above the field, and a little room below it
        double free = blockHeight - 12 - 39 - 4 - 5 - TOPIC_PAD;
        return (int) Math.max(1, Math.min(4, Math.floor(free / TOPIC_LINE)));
    }

    /**
     * The topic of a session: as wide as the block allows, and it wraps onto more lines as the text grows,
     * up to {@code rows}; past that it scrolls, and the tooltip shows all of it. Enter and Tab leave it.
     */
    private TextArea topicField(Block b, boolean lightText, int rows) {
        TextArea topic = new TextArea(state.topic(b.session()));
        topic.getStyleClass().add("topic");
        topic.setWrapText(rows > 1);                    // a one-line field scrolls sideways, like a text field
        topic.setMaxWidth(Double.MAX_VALUE);
        topic.setPromptText("What will you work on?");
        topic.setAccessibleText("Topic for session " + b.session());
        topic.setStyle(lightText
                ? "-fx-background-color: rgba(255,255,255,0.14); -fx-border-color: rgba(255,255,255,0.6);"
                        + " -fx-text-fill: white; -fx-prompt-text-fill: rgba(255,255,255,0.85);"
                : "-fx-background-color: rgba(255,255,255,0.7); -fx-border-color: rgba(0,0,0,0.32);"
                        + " -fx-text-fill: #1B1A18; -fx-prompt-text-fill: rgba(27,26,24,0.7);");
        Tooltip whole = new Tooltip();
        whole.setWrapText(true);
        whole.setMaxWidth(360);
        Runnable fit = () -> {
            fitTopic(topic, rows);
            whole.setText(topic.getText());
            topic.setTooltip(topic.getText().isBlank() ? null : whole);
        };
        topic.textProperty().addListener((obs, was, now) -> {
            String flat = now.replaceAll("[\\r\\n\\t]+", " ");   // one line of text, also when pasted
            if (!flat.equals(now)) {
                topic.setText(flat);
                return;
            }
            state.setTopic(b.session(), now);
            fit.run();
        });
        topic.widthProperty().addListener((obs, was, now) -> fitTopic(topic, rows));
        topic.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER || e.getCode() == javafx.scene.input.KeyCode.TAB) {
                e.consume();
                grid.requestFocus();                     // done typing: the timetable may redraw again
            }
        });
        fit.run();
        return topic;
    }

    /** Makes the field as tall as its text needs, from one line up to {@code rows}. */
    private static void fitTopic(TextArea topic, int rows) {
        javafx.scene.text.Text probe = new javafx.scene.text.Text(topic.getText().isEmpty() ? "x" : topic.getText());
        probe.setFont(topic.getFont());
        double width = topic.getWidth() - 24;
        if (width > 0 && rows > 1) {
            probe.setWrappingWidth(width);
        }
        javafx.scene.text.Text line = new javafx.scene.text.Text("x");
        line.setFont(topic.getFont());
        double lineHeight = line.getLayoutBounds().getHeight();
        int lines = (int) Math.round(probe.getLayoutBounds().getHeight() / lineHeight);
        double height = TOPIC_PAD + Math.max(TOPIC_LINE, lineHeight) * Math.max(1, Math.min(rows, lines));
        topic.setMinHeight(height);
        topic.setPrefHeight(height);
        topic.setMaxHeight(height);
    }

    /** Text colour as inline style: a stylesheet rule would win over {@code setTextFill}. */
    private static String fill(Color c) {
        return "-fx-text-fill: " + String.format("#%02X%02X%02X",
                Math.round(c.getRed() * 255), Math.round(c.getGreen() * 255), Math.round(c.getBlue() * 255)) + ";";
    }

    private static String icon(BlockKind kind) {
        return switch (kind) {
            case FOCUS -> "focus";
            case BREAK, LONG_BREAK -> "break";
            case MEAL -> "meal";
            case GYM -> "gym";
            case WAKE -> "wake";
            case LEISURE -> "leisure";
            case EVENT -> "event";
        };
    }

    private static Tone tone(Block b, Status status, boolean dark) {
        if (dark) {
            return darkTone(b, status);
        }
        String line = "-fx-border-style: segments(6, 4); -fx-border-width: ";
        return switch (b.kind()) {
            case FOCUS -> switch (status) {
                case ACTIVE -> new Tone("#8E2A15", WHITE, "");
                case DONE -> new Tone("#F4DCD5", Color.web("#7A2312"), "");
                case SKIPPED -> new Tone("#F1EEEA", Color.web("#6B655E"), "");
                case TODO -> b.stretch()
                        ? new Tone("white", Color.web("#8E2A15"), "-fx-border-color: #B93A22; " + line + "2;")
                        : new Tone("#B93A22", WHITE, "");
            };
            case BREAK, LONG_BREAK -> switch (status) {
                case ACTIVE -> new Tone("#1F7A68", WHITE, "");
                case DONE -> new Tone("#EEF4F2", Color.web("#4A6B63"), "");
                case SKIPPED -> new Tone("#F1EEEA", Color.web("#6B655E"), "");
                case TODO -> new Tone("#DCEBE6", Color.web("#17493E"), "");
            };
            case MEAL -> new Tone("#F5E4B8", Color.web("#5A400D"), "");
            case GYM -> new Tone("#24406E", WHITE, "");
            case WAKE -> new Tone("transparent", Color.web("#5F5B55"), "-fx-border-color: #BDB7AC; " + line + "1;");
            case EVENT -> new Tone("white", INK, "-fx-border-color: #1B1A18; -fx-border-width: 2;");
            case LEISURE -> new Tone(
                    "linear-gradient(from 0px 0px to 14px 14px, repeat, #E4D9F2 0%, #E4D9F2 50%, #F7F3FB 50%, #F7F3FB 100%)",
                    Color.web("#3F2467"), "-fx-border-color: #9C84C4; " + line + "1;");
        };
    }

    /** The same blocks on a dark page: deep tints instead of pale ones, light text everywhere. */
    private static Tone darkTone(Block b, Status status) {
        String line = "-fx-border-style: segments(6, 4); -fx-border-width: ";
        Color light = Color.web("#F2EEE8");
        return switch (b.kind()) {
            case FOCUS -> switch (status) {
                case ACTIVE -> new Tone("#8E2A15", WHITE, "", true);
                case DONE -> new Tone("#3A2420", Color.web("#F0B8A8"), "", true);
                case SKIPPED -> new Tone("#262421", Color.web("#8F8981"), "", true);
                case TODO -> b.stretch()
                        ? new Tone("#211F1C", Color.web("#FF9D84"), "-fx-border-color: #D4533A; " + line + "2;", true)
                        : new Tone("#B93A22", WHITE, "", true);
            };
            case BREAK, LONG_BREAK -> switch (status) {
                case ACTIVE -> new Tone("#1F7A68", WHITE, "", true);
                case DONE -> new Tone("#1B2A27", Color.web("#86AFA5"), "", true);
                case SKIPPED -> new Tone("#262421", Color.web("#8F8981"), "", true);
                case TODO -> new Tone("#1E3A33", Color.web("#BDE5D9"), "", true);
            };
            case MEAL -> new Tone("#4A3B1C", Color.web("#F3DFA8"), "", true);
            case GYM -> new Tone("#24406E", WHITE, "", true);
            case WAKE -> new Tone("transparent", Color.web("#A9A39A"), "-fx-border-color: #5A554D; " + line + "1;", true);
            case EVENT -> new Tone("#211F1C", light, "-fx-border-color: #F2EEE8; -fx-border-width: 2;", true);
            case LEISURE -> new Tone(
                    "linear-gradient(from 0px 0px to 14px 14px, repeat, #3A2E52 0%, #3A2E52 50%, #2B2240 50%, #2B2240 100%)",
                    Color.web("#E0D2F7"), "-fx-border-color: #7B63A6; " + line + "1;", true);
        };
    }
}
