package pomodoro.ui;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;

/** Pill-shaped choices of which exactly one is selected, like the focus length options. */
final class ChipGroup<T> extends FlowPane {
    private final ToggleGroup group = new ToggleGroup();
    private final Map<T, ToggleButton> chips = new LinkedHashMap<>();
    private boolean quiet;

    ChipGroup(String name, List<T> options, Function<T, String> label, T selected, Consumer<T> onPick) {
        super(8, 8);
        getStyleClass().add("chip-group");
        setAccessibleText(name);
        for (T option : options) {
            ToggleButton chip = new ToggleButton(label.apply(option));
            chip.getStyleClass().add("chip");
            chip.setToggleGroup(group);
            chip.setUserData(option);
            chip.setSelected(option.equals(selected));
            chips.put(option, chip);
            getChildren().add(chip);
        }
        group.selectedToggleProperty().addListener((obs, was, now) -> {
            if (now == null) {
                was.setSelected(true);          // one chip always stays on
            } else if (!quiet) {
                @SuppressWarnings("unchecked")
                T picked = (T) now.getUserData();
                onPick.accept(picked);
            }
        });
    }

    /** Selects a chip without telling the listener, for changes the program makes itself. */
    void selectQuietly(T option) {
        ToggleButton chip = chips.get(option);
        if (chip != null) {
            quiet = true;
            chip.setSelected(true);
            quiet = false;
        }
    }
}
