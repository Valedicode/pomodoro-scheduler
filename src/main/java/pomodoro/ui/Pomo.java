package pomodoro.ui;

import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.StrokeLineCap;

/**
 * Pomo, the little tomato that cheers when a session is done: a round body, a leaf on top, big eyes,
 * pink cheeks and a smile. Drawn from plain shapes around the point (0, 0), about 130 px across.
 * With {@code crowned} it wears a gold crown, for a day that is done.
 */
final class Pomo extends Group {
    private static final Color OUTLINE = Color.web("#6E2112");

    Pomo(boolean crowned) {
        Circle body = new Circle(0, 8, 52);
        body.setFill(new RadialGradient(0, 0, -16, -14, 78, false, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#F2745A")), new Stop(1, Color.web("#C2412A"))));
        body.setStroke(OUTLINE);
        body.setStrokeWidth(3);

        Group leaves = new Group();
        for (int angle : new int[] {-48, 0, 48}) {
            Ellipse leaf = new Ellipse(0, -18, 8, 20);
            leaf.setFill(Color.web("#43A36A"));
            leaf.setStroke(Color.web("#1F6B42"));
            leaf.setStrokeWidth(2);
            leaf.setRotate(angle);
            leaves.getChildren().add(leaf);
        }
        leaves.setTranslateY(-40);

        Group face = new Group();
        for (int side : new int[] {-1, 1}) {
            Circle eye = new Circle(side * 18, 4, 8);
            eye.setFill(Color.web("#2B1A16"));
            Circle shine = new Circle(side * 18 + 3, 1, 3);
            shine.setFill(Color.WHITE);
            Ellipse cheek = new Ellipse(side * 34, 20, 9, 6);
            cheek.setFill(Color.web("#FF9DAE", 0.75));
            face.getChildren().addAll(cheek, eye, shine);
        }
        Arc smile = new Arc(0, 18, 11, 8, 200, 140);
        smile.setType(ArcType.OPEN);
        smile.setFill(null);
        smile.setStroke(Color.web("#2B1A16"));
        smile.setStrokeWidth(3);
        smile.setStrokeLineCap(StrokeLineCap.ROUND);
        face.getChildren().add(smile);

        getChildren().addAll(body, face, leaves);
        if (crowned) {
            Polygon crown = new Polygon(-22, -44, -22, -66, -11, -54, 0, -72, 11, -54, 22, -66, 22, -44);
            crown.setFill(Color.web("#F5C542"));
            crown.setStroke(Color.web("#8A6A12"));
            crown.setStrokeWidth(2.5);
            crown.setTranslateY(-22);
            getChildren().add(crown);
        }
        setMouseTransparent(true);
    }
}
