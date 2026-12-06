package pomodoro.ui;

import java.util.function.IntConsumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;

/** A whole number of minutes with a "min" suffix. Entries below {@code min} go back to the last good value. */
final class MinutesField extends StackPane {
    private int value;
    private final TextField field;

    MinutesField(int value, int min, String accessibleName, IntConsumer onChange) {
        this.value = value;
        setMaxWidth(Double.MAX_VALUE);
        field = new TextField(Integer.toString(value));
        field.setMaxWidth(Double.MAX_VALUE);
        field.getStyleClass().addAll("field", "minutes-field");
        field.setAccessibleText(accessibleName);
        field.setTextFormatter(new javafx.scene.control.TextFormatter<String>(
                change -> change.getControlNewText().matches("\\d{0,3}") ? change : null));

        Label suffix = new Label("min");
        suffix.getStyleClass().add("suffix");
        suffix.setMouseTransparent(true);
        StackPane.setAlignment(suffix, Pos.CENTER_RIGHT);
        StackPane.setMargin(suffix, new Insets(0, 14, 0, 0));

        Runnable commit = () -> {
            try {
                int parsed = Integer.parseInt(field.getText());
                if (parsed >= min) {
                    this.value = parsed;
                    onChange.accept(parsed);
                }
            } catch (NumberFormatException e) {
                // empty: go back to the last good value
            }
            field.setText(Integer.toString(this.value));
        };
        field.setOnAction(e -> commit.run());
        field.focusedProperty().addListener((obs, was, now) -> {
            if (!now) {
                commit.run();
            }
        });
        getChildren().addAll(field, suffix);
    }

    /** Shows a value set by the program, without telling the change listener. */
    void set(int newValue) {
        value = newValue;
        field.setText(Integer.toString(newValue));
    }
}
