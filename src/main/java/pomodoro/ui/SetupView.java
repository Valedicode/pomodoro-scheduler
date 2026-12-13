package pomodoro.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import pomodoro.core.DayConfig;
import pomodoro.core.DayType;
import pomodoro.core.Goal;
import pomodoro.core.Peak;

/** The setup screen: asks about the day and builds a {@link DayConfig} from the answers. */
public final class SetupView {
    private static final List<Integer> FOCUS = List.of(25, 35, 50, 90);
    private static final List<Integer> BREAKS = List.of(5, 10, 15);
    private static final List<Integer> LONG_BREAKS = List.of(15, 20, 30, 45);
    private static final List<Integer> BUFFERS = List.of(0, 10, 15, 20);
    /** Stands for the "Custom" chip next to the long break presets. */
    private static final int CUSTOM = -1;

    private final SetupForm form;
    private final Consumer<DayConfig> onBuild;
    private final Consumer<DayConfig> onUpdate;
    private final Label problem = new Label();
    private final Button build;
    private final Button update = new Button("Update today  →");
    private final ScrollPane root = new ScrollPane();

    /** Setup before there is a day: one button builds it. */
    public SetupView(SetupForm form, Consumer<DayConfig> onBuild) {
        this(form, onBuild, null);
    }

    /**
     * Setup while a day is running. With {@code onUpdate} there are two ways out: update today, which
     * keeps the progress and re-plans what is still to come, or start a new schedule from scratch.
     */
    public SetupView(SetupForm form, Consumer<DayConfig> onBuild, Consumer<DayConfig> onUpdate) {
        this.form = form;
        this.onBuild = onBuild;
        this.onUpdate = onUpdate;
        this.build = new Button(onUpdate == null ? "Build my day  →" : "New schedule");

        VBox page = new VBox(24, header(), main());
        page.setMaxWidth(1200);
        page.setPadding(new Insets(0, 32, 80, 32));
        StackPane holder = new StackPane(page);
        holder.setAlignment(Pos.TOP_CENTER);

        root.setContent(holder);
        root.setFitToWidth(true);
        root.getStyleClass().add("page");
        refresh();
    }

    public ScrollPane root() {
        return root;
    }

    // ---- layout --------------------------------------------------------------------------

    private Node header() {
        Label brand = new Label("pomo/day");
        brand.getStyleClass().add("brand");
        Label step = new Label(onUpdate == null ? "Step 1 of 2 · Setup" : "Setup · today is running");
        step.getStyleClass().add("muted");
        HBox header = new HBox(10, logo(), brand, spacer(), step, Theme.switchControl());
        header.setSpacing(16);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(24, 0, 0, 0));
        return header;
    }

    private Node main() {
        Label title = new Label("Plan your day around what's already fixed.");
        title.getStyleClass().add("hero-title");
        title.setWrapText(true);
        Label text = new Label("Tell me when you eat and train, and when you want to be done. The free time in between becomes focus "
                + "sessions and breaks. It is a plan to lean on, and you can adjust it on the day.");
        text.getStyleClass().add("hero-text");
        text.setWrapText(true);
        VBox intro = new VBox(20, title, text);
        intro.setPadding(new Insets(8, 0, 0, 0));
        intro.setPrefWidth(400);
        intro.setMinWidth(320);
        intro.setMaxWidth(440);

        VBox cards = new VBox(20, dayCard(), mealsCard(), gymCard(), leisureCard(), rhythmCard(), goalsCard(),
                energyCard(), actions());
        HBox.setHgrow(cards, Priority.ALWAYS);

        HBox main = new HBox(64, intro, cards);
        main.setAlignment(Pos.TOP_LEFT);
        return main;
    }

    private Node dayCard() {
        Node finish = labelled("Finish studying by", new TimeField(form.finishBy, "Finish studying by", v -> {
            form.finishBy = v;
            refresh();
        }));
        Label note = new Label("The plan starts from the time you open the day and runs until then. You can move "
                + "the start on the day itself.");
        note.getStyleClass().add("note");
        note.setWrapText(true);
        return card("Your day", finish, note);
    }

    private Node mealsCard() {
        GridPane grid = grid(28, 28, 28, 16);
        grid.addRow(0, muted("Meal"), muted("Starts at"), muted("Length"), centered(muted("Skip")));
        int r = 1;
        for (SetupForm.MealRow m : form.meals) {
            CheckBox skip = new CheckBox();
            skip.setSelected(m.skip);
            skip.setAccessibleText("Skip " + m.title.toLowerCase());
            skip.setOnAction(e -> m.skip = skip.isSelected());
            grid.addRow(r++,
                    rowLabel(m.title),
                    new TimeField(m.start, m.title + " start", v -> {
                        m.start = v;
                        refresh();
                    }),
                    new MinutesField(m.length, 5, m.title + " length in minutes", v -> {
                        m.length = v;
                        refresh();
                    }),
                    centered(skip));
        }
        return card("Meals", grid, note("Tick Skip for a meal you usually miss. On the day you can also skip one, "
                + "and a meal that is already over when you start is left out for you."));
    }

    private Node gymCard() {
        CheckBox on = new CheckBox("I'm going to the gym today");
        on.setSelected(form.gymOn);
        GridPane row = grid(28, 28, 28, 16);
        row.addRow(0, rowLabel("Workout"),
                new TimeField(form.gymStart, "Gym start", v -> {
                    form.gymStart = v;
                    refresh();
                }),
                new MinutesField(form.gymLength, 15, "Gym length in minutes", v -> {
                    form.gymLength = v;
                    refresh();
                }));
        row.disableProperty().bind(on.selectedProperty().not());
        on.setOnAction(e -> {
            form.gymOn = on.isSelected();
            refresh();
        });
        return card("Gym", on, row);
    }

    private Node leisureCard() {
        CheckBox on = new CheckBox("I want free time (going out, friends, downtime)");
        on.setSelected(form.leisureOn);
        GridPane row = grid(28, 28, 28, 16);
        row.addRow(0, rowLabel("Free time"),
                new TimeField(form.leisureStart, "Leisure start", v -> {
                    form.leisureStart = v;
                    refresh();
                }),
                new MinutesField(form.leisureLength, 15, "Leisure length in minutes", v -> {
                    form.leisureLength = v;
                    refresh();
                }));
        row.disableProperty().bind(on.selectedProperty().not());
        on.setOnAction(e -> {
            form.leisureOn = on.isSelected();
            refresh();
        });
        return card("Leisure", on, row,
                note("Shown as a flexible window, not a fixed appointment, so the day still works if it shifts."));
    }

    private Node rhythmCard() {
        ChipGroup<Integer> breaks = new ChipGroup<>("Break length", BREAKS, SetupView::minutes, form.shortBreak,
                v -> form.shortBreak = v);
        Stepper unit = new Stepper(form.sessionsPerUnit, 2, 8, "Fewer sessions in a unit",
                "More sessions in a unit", v -> form.sessionsPerUnit = v);
        ChipGroup<Integer> focus = new ChipGroup<>("Focus session length", FOCUS, SetupView::minutes, form.focus, v -> {
            form.chooseFocus(v);
            breaks.selectQuietly(form.shortBreak);
            unit.set(form.sessionsPerUnit);
        });

        boolean custom = !LONG_BREAKS.contains(form.longBreak);
        MinutesField customLong = new MinutesField(form.longBreak, 5, "Custom long break in minutes",
                v -> form.longBreak = v);
        customLong.setMaxWidth(180);
        show(customLong, custom);
        List<Integer> longOptions = new ArrayList<>(LONG_BREAKS);
        longOptions.add(CUSTOM);
        ChipGroup<Integer> longBreaks = new ChipGroup<>("Long break length", longOptions,
                v -> v == CUSTOM ? "Custom" : minutes(v), custom ? CUSTOM : form.longBreak, v -> {
                    show(customLong, v == CUSTOM);
                    if (v == CUSTOM) {
                        customLong.set(form.longBreak);
                    } else {
                        form.longBreak = v;
                    }
                });

        Label unitHint = new Label("sessions in a row, then a long break");
        unitHint.getStyleClass().add("muted");
        HBox unitRow = new HBox(14, unit, unitHint);
        unitRow.setAlignment(Pos.CENTER_LEFT);

        ChipGroup<Integer> buffers = new ChipGroup<>("Buffer after meals and gym", BUFFERS,
                v -> v == 0 ? "None" : minutes(v), form.buffer, v -> form.buffer = v);

        return card("Pomodoro rhythm",
                section("Focus session", focus),
                section("Break", breaks),
                section("Long break", longBreaks, customLong),
                section("Sessions in one unit", unitRow,
                        note("The long break only comes if it fits before the next meal or event.")),
                section("Buffer after meals and gym", buffers,
                        note("Meals, showers and travel always run over. This slack is left empty after each one.")));
    }

    private Node goalsCard() {
        GridPane grid = grid(30, 35, 35);
        grid.addRow(0, muted("Day type"), muted("Core"), muted("Stretch"));
        int r = 1;
        for (DayType type : DayType.values()) {
            String day = type.label().toLowerCase();
            Goal goal = form.goals.get(type);
            Stepper core = new Stepper(goal.core(), 0, 12, "Fewer core sessions on " + day + " days",
                    "More core sessions on " + day + " days",
                    v -> form.goals.put(type, new Goal(v, form.goals.get(type).stretch())));
            Stepper stretch = new Stepper(goal.stretch(), 0, 6, "Fewer stretch sessions on " + day + " days",
                    "More stretch sessions on " + day + " days",
                    v -> form.goals.put(type, new Goal(form.goals.get(type).core(), v)));
            grid.addRow(r++, rowLabel(type.label()), core, stretch);
        }
        return card("Daily goals",
                note("Core sessions make it a good day. Stretch sessions are a bonus and drop first when time runs short."),
                grid);
    }

    private Node energyCard() {
        ChipGroup<Peak> peaks = new ChipGroup<>("Sharpest time of day", List.of(Peak.values()),
                SetupView::peakName, form.peak, v -> form.peak = v);
        return card("Energy", muted("When are you sharpest?"), peaks,
                note("Sessions in those hours are marked as peak, a good place for your hardest topics."));
    }

    private Node actions() {
        problem.getStyleClass().add("problem");
        problem.setWrapText(true);
        build.setId("build-day");
        build.setOnAction(e -> onBuild.accept(form.toConfig()));
        HBox row = new HBox(16, spacer(), problem);
        if (onUpdate == null) {
            build.getStyleClass().add("primary");
            row.getChildren().add(build);
        } else {
            Label hint = new Label("Update keeps today's progress. A new schedule starts the day over.");
            hint.getStyleClass().add("muted");
            hint.setWrapText(true);
            build.getStyleClass().add("outline");
            build.setAccessibleText("New schedule, starts the day over");
            update.setId("update-day");
            update.getStyleClass().add("primary");
            update.setOnAction(e -> onUpdate.accept(form.toConfig()));
            build.setMinWidth(Region.USE_PREF_SIZE);    // the hint wraps; the buttons keep their words
            update.setMinWidth(Region.USE_PREF_SIZE);
            row.getChildren().addAll(hint, build, update);
        }
        row.setAlignment(Pos.CENTER_RIGHT);
        row.setPadding(new Insets(4, 0, 0, 0));
        return row;
    }

    // ---- state ---------------------------------------------------------------------------

    private void refresh() {
        String message = form.problem();
        problem.setText(message == null ? "" : message);
        show(problem, message != null);
        build.setDisable(message != null);
        update.setDisable(message != null);
    }

    // ---- small helpers -------------------------------------------------------------------

    private static VBox card(String title, Node... body) {
        Label heading = new Label(title);
        heading.getStyleClass().add("card-title");
        VBox card = new VBox(16, heading);
        card.getChildren().addAll(body);
        card.getStyleClass().add("card");
        return card;
    }

    private static VBox section(String title, Node... body) {
        VBox box = new VBox(10, muted(title));
        box.getChildren().addAll(body);
        return box;
    }

    private static VBox labelled(String text, Node field) {
        VBox box = new VBox(8, muted(text), field);
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private static GridPane grid(double... percentWidths) {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        for (double p : percentWidths) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(p);
            grid.getColumnConstraints().add(c);
        }
        return grid;
    }

    private static Label muted(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("muted");
        return l;
    }

    private static Label note(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("note");
        l.setWrapText(true);
        return l;
    }

    private static Label rowLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("row-label");
        return l;
    }

    private static Node centered(Node node) {
        GridPane.setHalignment(node, HPos.CENTER);
        return node;
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static String minutes(int m) {
        return m + " min";
    }

    private static String peakName(Peak p) {
        String name = p.name();
        return name.charAt(0) + name.substring(1).toLowerCase();
    }

    private static Node logo() {
        Circle track = new Circle(14, 14, 14);
        track.getStyleClass().add("logo-track");
        Arc arc = new Arc(14, 14, 14, 14, 90, -250);
        arc.setType(ArcType.ROUND);
        arc.setFill(Color.web("#B93A22"));
        Circle hole = new Circle(14, 14, 7);
        hole.getStyleClass().add("logo-hole");
        Pane logo = new Pane(track, arc, hole);
        logo.setMinSize(28, 28);
        logo.setPrefSize(28, 28);
        logo.setMaxSize(28, 28);
        return logo;
    }
}
