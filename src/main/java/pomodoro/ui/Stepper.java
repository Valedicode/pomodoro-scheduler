package pomodoro.ui;

import java.util.function.IntConsumer;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

/** A number with minus and plus buttons. */
final class Stepper extends HBox {
    private int value;
    private final int min;
    private final int max;
    private final Label number = new Label();
    private final Button less;
    private final Button more;

    Stepper(int value, int min, int max, String lessLabel, String moreLabel, IntConsumer onChange) {
        super(6);
        this.min = min;
        this.max = max;
        setAlignment(Pos.CENTER_LEFT);

        less = round("−", lessLabel);
        more = round("+", moreLabel);
        number.getStyleClass().add("stepper-value");

        less.setOnAction(e -> {
            set(this.value - 1);
            onChange.accept(this.value);
        });
        more.setOnAction(e -> {
            set(this.value + 1);
            onChange.accept(this.value);
        });
        set(value);
        getChildren().addAll(less, number, more);
    }

    /** Shows a new value, kept between min and max, without calling back. */
    void set(int newValue) {
        value = Math.max(min, Math.min(max, newValue));
        number.setText(Integer.toString(value));
        less.setDisable(value <= min);
        more.setDisable(value >= max);
    }

    private static Button round(String symbol, String accessibleName) {
        Button b = new Button(symbol);
        b.getStyleClass().add("round");
        b.setAccessibleText(accessibleName);
        return b;
    }
}
