package pomodoro.ui;

import java.util.function.IntConsumer;
import javafx.scene.control.TextField;
import pomodoro.core.Minutes;

/** A time of day as {@code HH:mm}. Typing is checked when you leave the field or press Enter; a bad entry goes back. */
final class TimeField extends TextField {
    private int minutes;

    TimeField(int minutes, String accessibleName, IntConsumer onChange) {
        this.minutes = minutes;
        setText(Minutes.format(minutes));
        setAccessibleText(accessibleName);
        getStyleClass().add("field");
        setPrefColumnCount(5);
        setMaxWidth(Double.MAX_VALUE);

        Runnable commit = () -> {
            try {
                int parsed = Minutes.parse(getText().trim());
                if (parsed > 24 * 60) {
                    throw new IllegalArgumentException();
                }
                this.minutes = parsed;
                onChange.accept(parsed);
            } catch (RuntimeException e) {
                // not a time: go back to the last good one
            }
            setText(Minutes.format(this.minutes));
        };
        setOnAction(e -> commit.run());
        focusedProperty().addListener((obs, was, now) -> {
            if (!now) {
                commit.run();
            }
        });
    }
}
