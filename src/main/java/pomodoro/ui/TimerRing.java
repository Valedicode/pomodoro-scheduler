package pomodoro.ui;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.StrokeLineCap;

/** A ring that fills clockwise as the block runs, with the time left and a line of text inside. */
final class TimerRing extends StackPane {
    private static final double STROKE = 14;

    private final Arc progress;
    private final Label time = new Label();
    private final Label sub = new Label();

    TimerRing(double size) {
        double radius = size / 2 - STROKE / 2;

        Circle track = new Circle(size / 2, size / 2, radius);
        track.setFill(Color.WHITE);
        track.setStroke(Color.web("#ECE8E1"));
        track.setStrokeWidth(STROKE);

        progress = new Arc(size / 2, size / 2, radius, radius, 90, 0);
        progress.setType(ArcType.OPEN);
        progress.setFill(Color.TRANSPARENT);
        progress.setStrokeWidth(STROKE);
        progress.setStrokeLineCap(StrokeLineCap.BUTT);

        Pane ring = new Pane(track, progress);
        ring.setMinSize(size, size);
        ring.setPrefSize(size, size);
        ring.setMaxSize(size, size);

        time.getStyleClass().add("ring-time");
        time.setAccessibleText("Time left");
        sub.getStyleClass().add("ring-sub");
        VBox text = new VBox(6, time, sub);
        text.setAlignment(Pos.CENTER);
        text.setMaxWidth(size - 64);
        text.setMouseTransparent(true);

        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        getChildren().addAll(ring, text);
    }

    /** @param fraction how far the block has come, 0 to 1 */
    void update(double fraction, Color color, String timeText, String subText) {
        progress.setStroke(color);
        progress.setLength(-360 * Math.max(0, Math.min(1, fraction)));
        if (!timeText.equals(time.getText())) {
            time.setText(timeText);
        }
        if (!subText.equals(sub.getText())) {
            sub.setText(subText);
        }
    }
}
