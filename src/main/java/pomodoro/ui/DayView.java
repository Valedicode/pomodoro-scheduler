package pomodoro.ui;

import java.util.List;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.Duration;
import pomodoro.core.DayType;
import pomodoro.core.FixedEvent;
import pomodoro.core.Minutes;
import pomodoro.core.Plan;
import pomodoro.timer.PomodoroTimer.State;

/**
 * The day screen: the timer card, today's progress and the "adjust today" panel on the left, the
 * timetable on the right, and the break prompt over everything. It holds no rules of its own: it
 * draws {@link DayState} and passes clicks to it.
 */
public final class DayView {
    private static final Color RED = Color.web("#B93A22");
    private static final Color GREEN = Color.web("#1F7A68");

    private final DayState state;
    private final Runnable onEditSetup;
    private final Runnable onMini;
    private final StackPane root = new StackPane();
    private final Timeline ticker;
    private boolean promptDismissed;
    /** Redraws at once when the theme flips; held here, because the switch only holds it weakly. */
    private final ChangeListener<Boolean> themeListener = (obs, was, now) -> refresh();

    // timer card
    private final Circle dot = new Circle(5);
    private final Label phase = new Label();
    private final Label session = new Label();
    private final TimerRing ring = new TimerRing(280);
    private final Button toggle = new Button();
    private final Button reset = new Button();
    private final Button skip = new Button();
    private final Button finish = new Button("Finish early");
    private final Label upNext = new Label();

    // today
    private final Label coreDone = new Label();
    private final Label ofLabel = new Label();
    private final Label stretch = new Label();
    private final Label goal = new Label("Goal reached");
    private final FlowPane pips = new FlowPane(6, 6);
    private final Label pipsLabel = new Label();
    private final Label focusTime = new Label();

    // adjust today
    private final Label dayHint = new Label();
    private final Label startHint = new Label();
    private final Label lateHint = new Label();
    private final Button pushBack = new Button();
    private final Button undoPush = new Button("Undo");
    private final Button dropStretch = new Button();
    private final FlowPane mealChips = new FlowPane(8, 8);
    private final VBox events = new VBox(8);
    private final Label summary = new Label();
    private final Label warning = new Label();

    private final TimetableView timetable;
    private final BreakPromptView prompt;
    private final BlockEditorView editor;
    private final CelebrationView celebration = new CelebrationView();
    private final java.util.function.Consumer<DayState.Celebration> celebrationListener = c -> celebration.play(c);

    public DayView(DayState state, Runnable onEditSetup, Runnable onMini) {
        this.state = state;
        this.onEditSetup = onEditSetup;
        this.onMini = onMini;
        this.timetable = new TimetableView(state);
        this.prompt = new BreakPromptView(
                () -> act(state::toggle),
                minutes -> act(() -> state.timer().extend(minutes)),
                () -> {
                    promptDismissed = true;
                    refresh();
                });

        this.editor = new BlockEditorView(state, this::act);
        timetable.onEdit(editor::open);
        timetable.onSwap((dragged, target) -> act(() -> state.swap(dragged, target)));

        VBox left = new VBox(20, timerCard(), todayCard(), adjustCard());
        left.setMinWidth(380);
        left.setPrefWidth(420);
        left.setMaxWidth(440);

        ScrollPane tableScroll = new ScrollPane(card(timetable, 24));
        tableScroll.setFitToWidth(true);
        tableScroll.getStyleClass().add("page");
        HBox.setHgrow(tableScroll, Priority.ALWAYS);

        ScrollPane leftScroll = new ScrollPane(left);
        leftScroll.setFitToWidth(true);
        leftScroll.setMinWidth(440);
        leftScroll.setPrefWidth(460);
        leftScroll.getStyleClass().add("page");
        left.setPadding(new Insets(0, 16, 40, 0));

        HBox columns = new HBox(24, leftScroll, tableScroll);
        columns.setPadding(new Insets(0, 32, 0, 32));
        VBox.setVgrow(columns, Priority.ALWAYS);

        VBox page = new VBox(20, header(), columns);
        page.getStyleClass().add("page");
        page.setPadding(new Insets(0, 0, 24, 0));

        root.getChildren().addAll(page, prompt, editor, celebration);
        state.addOnCelebrate(celebrationListener);
        Shortcuts.spaceToggles(root, () -> act(state::toggle));
        root.getStyleClass().add("page");

        state.timer().addListener(this::refresh);
        Theme.darkProperty().addListener(new WeakChangeListener<>(themeListener));
        ticker = new Timeline(new KeyFrame(Duration.millis(250), e -> {
            state.timer().tick();
            refresh();
        }));
        ticker.setCycleCount(Animation.INDEFINITE);
        ticker.play();
        refresh();
    }

    public Region root() {
        return root;
    }

    /** Stops the clock that drives the screen. Call when the screen is replaced. */
    public void dispose() {
        ticker.stop();
        state.removeOnCelebrate(celebrationListener);
        celebration.close();
    }

    private void act(Runnable action) {
        action.run();
        refresh();
    }

    // ---- pieces ----------------------------------------------------------------------------

    private Node header() {
        Label logo = new Label("●");
        logo.setStyle("-fx-text-fill: #B93A22;");
        Label brand = new Label("pomo/day");
        brand.getStyleClass().add("brand");
        HBox left = new HBox(10, logo, brand);
        left.setAlignment(Pos.CENTER_LEFT);

        Label step = new Label("Your day");
        step.getStyleClass().add("muted");
        Button edit = new Button("Edit setup");
        edit.getStyleClass().add("outline");
        edit.setId("edit-setup");
        edit.setOnAction(e -> onEditSetup.run());

        CheckBox sound = new CheckBox("Sound");
        sound.setId("sound");
        sound.setSelected(state.soundEnabled());
        sound.selectedProperty().addListener((obs, was, on) -> state.setSoundEnabled(on));

        Button mini = new Button("Mini timer");
        mini.getStyleClass().add("outline");
        mini.setId("open-mini");
        mini.setOnAction(e -> onMini.run());

        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox bar = new HBox(12, left, gap, step, Theme.switchControl(), sound, mini, edit);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(24, 32, 0, 32));
        return bar;
    }

    private static VBox card(Node content, double padding) {
        VBox box = new VBox(content);
        box.getStyleClass().add("card");
        box.setPadding(new Insets(padding));
        return box;
    }

    private Node timerCard() {
        phase.getStyleClass().add("row-label");
        session.getStyleClass().add("muted");
        HBox head = new HBox(8, dot, phase, spacer(), session);
        head.setAlignment(Pos.CENTER_LEFT);

        toggle.getStyleClass().add("primary");
        toggle.setId("timer-toggle");
        toggle.setMaxWidth(Double.MAX_VALUE);
        toggle.setOnAction(e -> act(state::toggle));
        HBox.setHgrow(toggle, Priority.ALWAYS);

        reset.getStyleClass().add("round");
        reset.setId("timer-reset");
        reset.setAccessibleText("Reset this block");
        reset.setGraphic(Icons.ink("reset", 18));
        reset.setOnAction(e -> act(state::reset));
        skip.getStyleClass().add("round");
        skip.setId("timer-skip");
        skip.setAccessibleText("Skip this block");
        skip.setGraphic(Icons.ink("skip", 18));
        skip.setOnAction(e -> act(state::skip));
        skip.setTooltip(new javafx.scene.control.Tooltip("Skip: drops this block, it does not count"));
        reset.setTooltip(new javafx.scene.control.Tooltip("Reset this block to the start"));
        finish.getStyleClass().add("link");
        finish.setId("timer-finish");
        finish.setTooltip(new javafx.scene.control.Tooltip(
                "Done sooner than planned: counts the session and offers the break"));
        finish.setOnAction(e -> act(state::finishEarly));
        HBox controls = new HBox(10, reset, toggle, skip);
        controls.setAlignment(Pos.CENTER);

        upNext.getStyleClass().add("muted");
        upNext.setWrapText(true);
        VBox box = new VBox(16, head, centered(ring), controls, centered(finish), upNext);
        box.getStyleClass().add("card");
        return box;
    }

    private Node todayCard() {
        Label title = new Label("Today");
        title.getStyleClass().add("card-title");
        coreDone.getStyleClass().add("big-number");
        ofLabel.getStyleClass().add("muted");
        HBox count = new HBox(8, coreDone, ofLabel);
        count.setAlignment(Pos.BASELINE_LEFT);
        goal.getStyleClass().add("badge");
        stretch.getStyleClass().add("muted");
        pipsLabel.getStyleClass().add("muted");
        focusTime.getStyleClass().add("row-label");
        Label focusCaption = new Label("Focus time");
        focusCaption.getStyleClass().add("muted");
        HBox focus = new HBox(8, focusCaption, spacer(), focusTime);
        VBox box = new VBox(12, title, count, goal, stretch, pips, pipsLabel, focus);
        box.getStyleClass().add("card");
        return box;
    }

    private Node adjustCard() {
        Label title = new Label("Adjust today");
        title.getStyleClass().add("card-title");
        Label sub = new Label("Plans change. The rest of the day re-flows.");
        sub.getStyleClass().add("muted");
        sub.setWrapText(true);

        ChipGroup<DayType> types = new ChipGroup<>("Type of day", List.of(DayType.values()), DayType::label,
                state.adjustments().dayType(), t -> act(() -> state.setDayType(t)));
        for (Label l : List.of(dayHint, startHint, lateHint, summary)) {
            l.getStyleClass().add("note");
            l.setWrapText(true);
        }

        TimeField start = new TimeField(state.start(), "Plan starts at", m -> act(() -> state.setStart(m)));
        start.setMaxWidth(140);

        pushBack.getStyleClass().add("outline");
        pushBack.setId("push-back");
        pushBack.setOnAction(e -> act(state::pushBack));
        undoPush.getStyleClass().add("link");
        undoPush.setId("undo-push");
        undoPush.setOnAction(e -> act(state::undoPush));
        HBox late = new HBox(8, pushBack, undoPush);
        late.setAlignment(Pos.CENTER_LEFT);

        dropStretch.getStyleClass().add("outline");
        dropStretch.setId("drop-stretch");
        dropStretch.setOnAction(e -> act(state::toggleDropStretch));

        warning.getStyleClass().add("problem");
        warning.setWrapText(true);

        VBox box = new VBox(12, title, sub,
                heading("Type of day"), types, dayHint,
                heading("Plan starts at"), start, startHint,
                heading("Running late"), late, lateHint,
                heading("Stretch sessions"), dropStretch,
                heading("Meals"), mealChips,
                heading("One-off events"), events, eventForm(),
                summary, warning);
        box.getStyleClass().add("card");
        return box;
    }

    private Node eventForm() {
        TextField name = new TextField();
        name.getStyleClass().add("field");
        name.setPromptText("Event name");
        name.setAccessibleText("Event name");
        int[] start = {Minutes.parse("18:00")};
        int[] length = {60};
        TimeField at = new TimeField(start[0], "Event start", m -> start[0] = m);
        at.setPrefWidth(110);
        MinutesField len = new MinutesField(length[0], 15, "Event length in minutes", m -> length[0] = m);
        len.setPrefWidth(130);
        Button add = new Button("Add event");
        add.setMinWidth(Region.USE_PREF_SIZE);          // never cut the label: the fields give way instead
        add.getStyleClass().add("outline");
        add.setId("add-event");
        add.setOnAction(e -> {
            at.fireEvent(new javafx.event.ActionEvent());   // pick up a time typed but not confirmed
            act(() -> state.addEvent(name.getText(), start[0], length[0]));
            name.clear();
        });
        HBox row = new HBox(8, at, len, add);
        row.setAlignment(Pos.CENTER_LEFT);
        return new VBox(8, name, row);
    }

    private static Label heading(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("row-label");
        VBox.setMargin(l, new Insets(8, 0, 0, 0));
        return l;
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private static Node centered(Node n) {
        HBox box = new HBox(n);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    // ---- drawing the state -----------------------------------------------------------------

    private void refresh() {
        Plan plan = state.timer().plan();
        var timer = state.timer();

        if (timer.state() != State.PROMPT) {
            promptDismissed = false;
        }
        DayState.Prompt p = state.prompt();
        if (p != null && !promptDismissed) {
            prompt.show(p);
        } else {
            prompt.hide();
        }

        // timer card
        Color color = switch (state.phase()) {
            case FOCUS -> RED;
            case BREAK -> GREEN;
            case DONE -> Theme.ink();
        };
        dot.setFill(color);
        phase.setText(state.phaseLabel());
        session.setText(state.sessionLabel(plan));
        ring.update(timer.progress(), color, state.timeText(), state.ringSub());
        toggle.setText(state.toggleLabel());
        toggle.setGraphic(Icons.of(state.running() ? "pause" : "play", Theme.onInk(), 18));
        reset.setDisable(timer.current() == null || timer.state() == State.PROMPT);
        skip.setDisable(timer.isDayOver());
        toggle.setDisable(state.waiting());
        boolean inBlock = timer.state() == State.RUNNING || timer.state() == State.PAUSED;
        finish.setVisible(inBlock);
        finish.setManaged(inBlock);
        String next = state.upNext();
        upNext.setText(next == null ? "" : next);
        upNext.setVisible(next != null);
        upNext.setManaged(next != null);

        // today
        coreDone.setText(Integer.toString(state.coreDone()));
        ofLabel.setText(state.ofLabel(plan));
        setShown(goal, state.goalReached(plan));
        stretch.setText(state.stretchLabel(plan));
        setShown(stretch, state.showStretch(plan));
        pipsLabel.setText(state.pipsLabel(plan));
        focusTime.setText(state.focusTimeText());
        drawPips(plan);

        // adjust today
        dayHint.setText(state.dayHint());
        startHint.setText(state.startHint());
        lateHint.setText(state.lateHint());
        pushBack.setText("Push back " + DayState.PUSH_STEP + " min");
        pushBack.setDisable(state.adjustments().lateMinutes() >= DayState.MAX_PUSH);
        setShown(undoPush, state.adjustments().lateMinutes() > 0);
        dropStretch.setText(state.adjustments().dropStretch() ? "Stretch dropped · bring it back" : "Drop stretch sessions");
        summary.setText(state.planSummary(plan));
        String warn = state.planWarning(plan);
        warning.setText(warn == null ? "" : warn);
        setShown(warning, warn != null);
        drawMeals();
        drawEvents();

        timetable.update(plan, timer.progress());
    }

    private static void setShown(Node n, boolean shown) {
        n.setVisible(shown);
        n.setManaged(shown);
    }

    private List<DayState.Pip> drawnPips;

    private void drawPips(Plan plan) {
        List<DayState.Pip> now = state.pips(plan);
        if (now.equals(drawnPips)) {
            return;
        }
        drawnPips = now;
        pips.getChildren().clear();
        for (DayState.Pip p : now) {
            Circle c = new Circle(7);
            c.getStyleClass().add("pip");
            if (p.done()) {
                c.getStyleClass().add("pip-done");
            }
            if (p.stretch()) {
                c.getStyleClass().add("pip-stretch");
            }
            if (p.current()) {
                c.getStyleClass().add("pip-current");
            }
            pips.getChildren().add(c);
        }
    }

    private List<DayState.MealChip> drawnMeals;

    private void drawMeals() {
        List<DayState.MealChip> now = state.mealChips();
        if (now.equals(drawnMeals)) {
            return;
        }
        drawnMeals = now;
        mealChips.getChildren().clear();
        for (DayState.MealChip m : now) {
            Button b = new Button(m.label());
            b.getStyleClass().add(m.skipped() ? "outline-on" : "outline");
            b.setId("meal-" + m.id());
            b.setDisable(m.auto());
            b.setOnAction(e -> act(() -> state.toggleMeal(m.id())));
            mealChips.getChildren().add(b);
        }
    }

    private List<FixedEvent> drawnEvents;

    private void drawEvents() {
        List<FixedEvent> now = state.adjustments().events();
        if (now.equals(drawnEvents)) {
            return;
        }
        drawnEvents = now;
        events.getChildren().clear();
        if (now.isEmpty()) {
            Label none = new Label("No events today.");
            none.getStyleClass().add("muted");
            events.getChildren().add(none);
        }
        for (FixedEvent e : now) {
            Label text = new Label(e.name() + "  " + Minutes.format(e.start()) + "–" + Minutes.format(e.end()));
            Button remove = new Button();
            remove.getStyleClass().add("icon-button");
            remove.setGraphic(Icons.ink("close", 14));
            remove.setAccessibleText("Remove " + e.name());
            remove.setId("remove-" + e.id());
            remove.setOnAction(ev -> act(() -> state.removeEvent(e.id())));
            HBox row = new HBox(8, text, spacer(), remove);
            row.setAlignment(Pos.CENTER_LEFT);
            events.getChildren().add(row);
        }
    }
}
