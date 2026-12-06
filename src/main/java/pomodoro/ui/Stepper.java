package pomodoro.ui;

import java.util.function.IntConsumer;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

/** A number with minus and plus buttons. */
final class Stepper extends HBox {
    private int value;

    Stepper(int value, int min, int max, String lessLabel, String moreLabel, IntConsumer onChange) {
        super(6);
        this.value = value;
        setAlignment(Pos.CENTER_LEFT);

        Button less = round("−", lessLabel);
        Button more = round("+", moreLabel);
        Label number = new Label(Integer.toString(value));
        number.getStyleClass().add("stepper-value");

        Runnable update = () -> {
            number.setText(Integer.toString(this.value));
            less.setDisable(this.value <= min);
            more.setDisable(this.value >= max);
            onChange.accept(this.value);
        };
        less.setOnAction(e -> {
            this.value = Math.max(min, this.value - 1);
            update.run();
        });
        more.setOnAction(e -> {
            this.value = Math.min(max, this.value + 1);
            update.run();
        });
        less.setDisable(value <= min);
        more.setDisable(value >= max);
        getChildren().addAll(less, number, more);
    }

    private static Button round(String symbol, String accessibleName) {
        Button b = new Button(symbol);
        b.getStyleClass().add("round");
        b.setAccessibleText(accessibleName);
        return b;
    }
}
