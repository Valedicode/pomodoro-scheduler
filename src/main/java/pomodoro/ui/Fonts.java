package pomodoro.ui;

import java.io.IOException;
import java.io.InputStream;
import javafx.scene.text.Font;

/**
 * Loads the bundled fonts so the app looks the same everywhere: Inter for text and Space Grotesk for titles and the
 * big numbers (both SIL Open Font License, see the licence files next to them).
 */
final class Fonts {
    private static boolean loaded;

    private Fonts() {}

    static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        for (String file : new String[] {"Inter-Regular.ttf", "Inter-Bold.ttf", "SpaceGrotesk-Regular.ttf", "SpaceGrotesk-Bold.ttf"}) {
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
