package pomodoro.ui;

import java.util.List;
import java.util.Map;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.transform.Scale;

/** The small line icons of the design, drawn from SVG path data on a 24 x 24 grid. */
final class Icons {
    private static final String CIRCLE_9 = "M3 12 a9 9 0 1 0 18 0 a9 9 0 1 0 -18 0";

    private static final Map<String, List<String>> STROKED = Map.ofEntries(
            Map.entry("focus", List.of(CIRCLE_9, "M8.5 12 a3.5 3.5 0 1 0 7 0 a3.5 3.5 0 1 0 -7 0")),
            Map.entry("break", List.of(
                    "M4 9 h13 v4 a5 5 0 0 1 -5 5 H9 a5 5 0 0 1 -5 -5 V9 z",
                    "M17 10 h1.5 a2 2 0 0 1 0 4 H17")),
            Map.entry("meal", List.of(
                    "M7 3 v18 M4 3 v5 a3 3 0 0 0 6 0 V3",
                    "M17 21 V3 c -2.2 1.2 -3.5 4 -3.5 8 H17")),
            Map.entry("gym", List.of("M6.5 6.5 v11 M17.5 6.5 v11 M3.5 9 v6 M20.5 9 v6 M6.5 12 h11")),
            Map.entry("wake", List.of(
                    "M8 12 a4 4 0 1 0 8 0 a4 4 0 1 0 -8 0",
                    "M12 2 v2 M12 20 v2 M4.9 4.9 l1.4 1.4 M17.7 17.7 l1.4 1.4 M2 12 h2 M20 12 h2 "
                            + "M4.9 19.1 l1.4 -1.4 M17.7 6.3 l1.4 -1.4")),
            Map.entry("leisure", List.of(CIRCLE_9, "M8 14.5 a5 5 0 0 0 8 0", "M9 9.5 h0.01 M15 9.5 h0.01")),
            Map.entry("event", List.of(
                    "M6 5 h12 a2 2 0 0 1 2 2 v11 a2 2 0 0 1 -2 2 H6 a2 2 0 0 1 -2 -2 V7 a2 2 0 0 1 2 -2 z",
                    "M4 10 h16 M9 3 v4 M15 3 v4")),
            Map.entry("check", List.of("M5 12.5 l4.5 4.5 L19 7.5")),
            Map.entry("reset", List.of("M3 12 a9 9 0 1 0 3 -6.7", "M3 4 v5 h5")),
            Map.entry("skip", List.of("M5 5 l9 7 -9 7 z", "M19 5 v14")),
            Map.entry("close", List.of("M6 6 l12 12 M18 6 L6 18")));

    private static final Map<String, List<String>> FILLED = Map.of(
            "play", List.of("M8 5.5 L20 12 L8 18.5 z"),
            "pause", List.of("M7 5 h3 v14 H7 z", "M14 5 h3 v14 h-3 z"));

    private Icons() {}

    /** A line icon in the text colour of the current theme, which the stylesheet decides. */
    static Node ink(String name, double size) {
        return of(name, null, size);
    }

    /**
     * An icon of the given size in the given colour, or, when {@code color} is null, in the theme's text
     * colour. Icons are decoration: they take no mouse input.
     */
    static Node of(String name, Color color, double size) {
        boolean filled = FILLED.containsKey(name);
        List<String> paths = filled ? FILLED.get(name) : STROKED.get(name);
        if (paths == null) {
            throw new IllegalArgumentException("unknown icon " + name);
        }
        Pane icon = new Pane();
        icon.setMinSize(size, size);
        icon.setPrefSize(size, size);
        icon.setMaxSize(size, size);
        icon.setMouseTransparent(true);
        for (String d : paths) {
            SVGPath path = new SVGPath();
            path.setContent(d);
            if (filled) {
                path.setFill(color);
            } else {
                if (color == null) {
                    path.getStyleClass().add("icon-ink");
                } else {
                    path.setFill(Color.TRANSPARENT);
                    path.setStroke(color);
                }
                path.setStrokeWidth(2);
                path.setStrokeLineCap(StrokeLineCap.ROUND);
                path.setStrokeLineJoin(StrokeLineJoin.ROUND);
            }
            path.getTransforms().add(new Scale(size / 24, size / 24, 0, 0));
            icon.getChildren().add(path);
        }
        return icon;
    }
}
