package pomodoro.ui;

import java.util.List;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.RotateTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/**
 * A small celebration that pops up when a session is done, and a bigger one when the day is: Pomo
 * bounces in, sparkles fly out (confetti for the day), and a dialogue box types out what happened,
 * like a game would. It closes by itself after a few seconds, or on any click.
 */
final class CelebrationView extends StackPane {
    private static final double STAGE_W = 340;
    private static final double STAGE_H = 230;
    private static final Duration SHOW_FOR = Duration.seconds(5);
    private static final List<Color> CONFETTI = List.of(Color.web("#F2745A"), Color.web("#43A36A"),
            Color.web("#F5C542"), Color.web("#6C8FD8"), Color.web("#C79BE6"));

    private final Pane stage = new Pane();
    private final Label text = new Label();
    private final Label more = new Label("▼");
    private final Region flash = new Region();
    private Animation running;
    private Timeline idle;
    private Timeline typing;
    private PauseTransition autoClose;
    private Pomo pomo;
    private String fullText = "";

    CelebrationView() {
        this(false);
    }

    /** Compact is for the small timer window: the same scene at about half the size. */
    CelebrationView(boolean compact) {
        getStyleClass().add("celebration-scrim");
        if (compact) {
            getStyleClass().add("celebration-compact");
        }
        setId("celebration");

        stage.setMinSize(STAGE_W, STAGE_H);
        stage.setPrefSize(STAGE_W, STAGE_H);
        stage.setMaxSize(STAGE_W, STAGE_H);
        stage.setMouseTransparent(true);

        text.getStyleClass().add("dialogue-text");
        text.setWrapText(true);
        text.setMinHeight(Region.USE_PREF_SIZE);
        more.getStyleClass().add("dialogue-more");
        StackPane.setAlignment(more, Pos.BOTTOM_RIGHT);
        StackPane box = new StackPane(text, more);
        box.getStyleClass().add("dialogue-box");
        box.setMaxWidth(compact ? 190 : 440);
        box.setMinHeight(Region.USE_PREF_SIZE);

        if (compact) {
            stage.setScaleX(0.52);
            stage.setScaleY(0.52);
        }
        // a Group reports the scaled size to the layout, so the small stage takes only the room it needs
        VBox column = new VBox(8, compact ? new Group(stage) : stage, box);
        column.setAlignment(Pos.CENTER);
        column.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);

        flash.setStyle("-fx-background-color: white;");
        flash.setMouseTransparent(true);
        flash.setOpacity(0);
        getChildren().addAll(column, flash);
        StackPane.setAlignment(column, Pos.CENTER);

        setOnMouseClicked(e -> close());
        setVisible(false);
        setManaged(false);
    }

    boolean isOpen() {
        return isVisible();
    }

    /** Pops Pomo up with what happened. A celebration already open is replaced. */
    void play(DayState.Celebration c) {
        stop();
        boolean day = c.kind() == DayState.CelebrationKind.DAY;
        stage.getChildren().clear();
        text.setText("");
        more.setOpacity(0);

        pomo = new Pomo(day);
        pomo.setLayoutX(STAGE_W / 2);
        pomo.setLayoutY(STAGE_H / 2 + 24);
        pomo.setScaleX(0);
        pomo.setScaleY(0);
        Group sparkles = new Group();
        sparkles.setLayoutX(STAGE_W / 2);
        sparkles.setLayoutY(STAGE_H / 2);
        stage.getChildren().addAll(sparkles, pomo);

        setVisible(true);
        setManaged(true);
        setOpacity(1);

        running = new ParallelTransition(pop(pomo), burst(sparkles, day ? 14 : 8), day ? confetti() : new PauseTransition(Duration.ONE));
        running.setOnFinished(e -> startIdle());
        running.play();
        if (day) {
            flash.setOpacity(0.85);
            FadeTransition fade = new FadeTransition(Duration.millis(700), flash);
            fade.setToValue(0);
            fade.play();
        }

        String full = c.title() + "\n" + c.detail();
        fullText = full;
        typing = new Timeline(new KeyFrame(Duration.millis(28), e -> {
            int next = text.getText().length() + 1;
            text.setText(full.substring(0, Math.min(next, full.length())));
            if (next >= full.length()) {
                more.setOpacity(1);
            }
        }));
        typing.setCycleCount(full.length());
        typing.setDelay(Duration.millis(350));
        typing.play();

        autoClose = new PauseTransition(SHOW_FOR);
        autoClose.setOnFinished(e -> close());
        autoClose.play();
    }

    /** Fades the celebration away. */
    void close() {
        if (!isVisible()) {
            return;
        }
        stop();
        setVisible(false);
        setManaged(false);
    }

    /** Jumps the animations ahead, so a picture can be taken without waiting (for the snapshot tool). */
    void jumpTo(Duration time) {
        running.jumpTo(time);
        typing.stop();
        text.setText(fullText);
        more.setOpacity(1);
        flash.setOpacity(0);
    }

    /** What the box says so far (for tests). */
    String shownText() {
        return text.getText();
    }

    private void stop() {
        for (Animation a : new Animation[] {running, idle, typing, autoClose}) {
            if (a != null) {
                a.stop();
            }
        }
        flash.setOpacity(0);
    }

    // ---- the animations ------------------------------------------------------------------

    /** Pomo springs up from below with a squash and a bounce. */
    private static Animation pop(Group pomo) {
        Interpolator ease = Interpolator.EASE_OUT;
        Timeline t = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(pomo.scaleXProperty(), 0), new KeyValue(pomo.scaleYProperty(), 0),
                        new KeyValue(pomo.translateYProperty(), 70)),
                new KeyFrame(Duration.millis(260), new KeyValue(pomo.scaleXProperty(), 1.18, ease),
                        new KeyValue(pomo.scaleYProperty(), 1.18, ease), new KeyValue(pomo.translateYProperty(), -12, ease)),
                new KeyFrame(Duration.millis(400), new KeyValue(pomo.scaleXProperty(), 0.94, ease),
                        new KeyValue(pomo.scaleYProperty(), 0.94, ease), new KeyValue(pomo.translateYProperty(), 0, ease)),
                new KeyFrame(Duration.millis(520), new KeyValue(pomo.scaleXProperty(), 1.0, ease),
                        new KeyValue(pomo.scaleYProperty(), 1.0, ease)));
        return t;
    }

    /** Then it keeps hopping on the spot, squashing a little when it lands. */
    private void startIdle() {
        idle = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(pomo.translateYProperty(), 0),
                        new KeyValue(pomo.scaleYProperty(), 0.94), new KeyValue(pomo.scaleXProperty(), 1.05)),
                new KeyFrame(Duration.millis(320), new KeyValue(pomo.translateYProperty(), -18, Interpolator.EASE_OUT),
                        new KeyValue(pomo.scaleYProperty(), 1.04, Interpolator.EASE_OUT),
                        new KeyValue(pomo.scaleXProperty(), 0.98, Interpolator.EASE_OUT)),
                new KeyFrame(Duration.millis(640), new KeyValue(pomo.translateYProperty(), 0, Interpolator.EASE_IN),
                        new KeyValue(pomo.scaleYProperty(), 0.94, Interpolator.EASE_IN),
                        new KeyValue(pomo.scaleXProperty(), 1.05, Interpolator.EASE_IN)));
        idle.setCycleCount(Animation.INDEFINITE);
        idle.play();
    }

    /** Four-point stars that fly out in a ring and fade. */
    private static Animation burst(Group into, int count) {
        ParallelTransition all = new ParallelTransition();
        for (int i = 0; i < count; i++) {
            double angle = Math.toRadians(i * 360.0 / count + 12);
            double distance = 110 + (i % 3) * 28;
            Polygon star = new Polygon(0, -11, 3, -3, 11, 0, 3, 3, 0, 11, -3, 3, -11, 0, -3, -3);
            star.setFill(i % 2 == 0 ? Color.web("#F5C542") : Color.web("#FFF3B0"));
            star.setStroke(Color.web("#C99A12"));
            star.setScaleX(0.2);
            star.setScaleY(0.2);
            star.setOpacity(0);
            into.getChildren().add(star);

            TranslateTransition fly = new TranslateTransition(Duration.millis(900), star);
            fly.setToX(Math.cos(angle) * distance);
            fly.setToY(Math.sin(angle) * distance * 0.7);
            fly.setInterpolator(Interpolator.EASE_OUT);
            Timeline grow = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(star.opacityProperty(), 1),
                            new KeyValue(star.scaleXProperty(), 0.2), new KeyValue(star.scaleYProperty(), 0.2)),
                    new KeyFrame(Duration.millis(350), new KeyValue(star.scaleXProperty(), 1.1),
                            new KeyValue(star.scaleYProperty(), 1.1)),
                    new KeyFrame(Duration.millis(900), new KeyValue(star.opacityProperty(), 0)));
            RotateTransition spin = new RotateTransition(Duration.millis(900), star);
            spin.setByAngle(i % 2 == 0 ? 180 : -180);
            ParallelTransition one = new ParallelTransition(fly, grow, spin);
            SequentialTransition delayed = new SequentialTransition(new PauseTransition(Duration.millis(120 + i * 18L)), one);
            all.getChildren().add(delayed);
        }
        return all;
    }

    /** Confetti that falls from the top of the stage, for a finished day. */
    private Animation confetti() {
        ParallelTransition all = new ParallelTransition();
        for (int i = 0; i < 26; i++) {
            Rectangle piece = new Rectangle(8, 14, CONFETTI.get(i % CONFETTI.size()));
            piece.setX(10 + (i * 37) % (STAGE_W - 20));
            piece.setY(-20);
            piece.setRotate(i * 23);
            stage.getChildren().add(piece);
            TranslateTransition fall = new TranslateTransition(Duration.millis(1600 + (i % 5) * 250L), piece);
            fall.setToY(STAGE_H + 40);
            fall.setInterpolator(Interpolator.EASE_IN);
            RotateTransition turn = new RotateTransition(Duration.millis(1600 + (i % 5) * 250L), piece);
            turn.setByAngle(360 + i * 15);
            all.getChildren().add(new SequentialTransition(new PauseTransition(Duration.millis((i % 9) * 90L)),
                    new ParallelTransition(fall, turn)));
        }
        return all;
    }
}
