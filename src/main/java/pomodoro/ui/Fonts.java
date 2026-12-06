package pomodoro.ui;

import java.io.IOException;
import java.io.InputStream;
import javafx.scene.text.Font;

/** Loads the bundled Inter fonts (SIL Open Font License, see Inter-LICENSE.txt) so the app looks the same everywhere. */
final class Fonts {
    private static boolean loaded;

    private Fonts() {}

    static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        for (String file : new String[] {"Inter-Regular.ttf", "Inter-Bold.ttf"}) {
            try (InputStream in = Fonts.class.getResourceAsStream("/pomodoro/ui/fonts/" + file)) {
                if (in == null || Font.loadFont(in, 14) == null) {
                    System.err.println("Could not load font " + file + "; falling back to the system font.");
                }
            } catch (IOException e) {
                System.err.println("Could not read font " + file + ": " + e.getMessage());
            }
        }
    }
}
