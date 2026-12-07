package pomodoro.ui;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

/**
 * Colours the window's title bar like the page, light or dark. Windows draws that bar, out of reach of
 * the stylesheets, so this asks its window manager directly. The exact colour needs Windows 11; older
 * versions at most switch between their own light and dark bar. Anywhere else, or if the call fails,
 * the bar simply stays as the system draws it.
 */
final class TitleBar {
    private static final int USE_DARK_MODE = 20;
    private static final int CAPTION_COLOR = 35;
    private static final int TEXT_COLOR = 36;

    private TitleBar() {}

    /** Paints the stage's bar each time it is shown and whenever the theme flips. */
    static void follow(Stage stage) {
        // later: the native window exists only once the stage is showing
        Runnable paint = () -> Platform.runLater(() -> paint(stage.getTitle(), Theme.isDark()));
        stage.showingProperty().addListener((obs, was, showing) -> {
            if (showing) {
                paint.run();
            }
        });
        ChangeListener<Boolean> theme = (obs, was, dark) -> paint.run();
        stage.getProperties().put("title-bar-theme", theme);       // the stage holds it, the switch holds it weakly
        Theme.darkProperty().addListener(new WeakChangeListener<>(theme));
    }

    /** Paints this app's windows that have the title; returns how many took the colour. */
    static int paint(String title, boolean dark) {
        if (!System.getProperty("os.name", "").startsWith("Windows")) {
            return 0;
        }
        try (Arena arena = Arena.ofConfined()) {
            Linker linker = Linker.nativeLinker();
            SymbolLookup user = SymbolLookup.libraryLookup("user32", arena);
            SymbolLookup dwm = SymbolLookup.libraryLookup("dwmapi", arena);
            MethodHandle findWindow = linker.downcallHandle(user.find("FindWindowExW").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                            ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            MethodHandle processOf = linker.downcallHandle(user.find("GetWindowThreadProcessId").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            MethodHandle setAttribute = linker.downcallHandle(dwm.find("DwmSetWindowAttribute").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT,
                            ValueLayout.ADDRESS, ValueLayout.JAVA_INT));

            MemorySegment name = arena.allocateFrom(title, StandardCharsets.UTF_16LE);
            MemorySegment pid = arena.allocate(ValueLayout.JAVA_INT);
            // the page and ink colours of app.css and dark.css
            MemorySegment mode = arena.allocateFrom(ValueLayout.JAVA_INT, dark ? 1 : 0);
            MemorySegment caption = arena.allocateFrom(ValueLayout.JAVA_INT,
                    colorRef(Color.web(dark ? "#161513" : "#F6F5F2")));
            MemorySegment text = arena.allocateFrom(ValueLayout.JAVA_INT,
                    colorRef(Color.web(dark ? "#F2EEE8" : "#1B1A18")));

            int painted = 0;
            MemorySegment window = MemorySegment.NULL;
            while (true) {
                window = (MemorySegment) findWindow.invokeExact(MemorySegment.NULL, window, MemorySegment.NULL, name);
                if (window.equals(MemorySegment.NULL)) {
                    return painted;
                }
                int thread = (int) processOf.invokeExact(window, pid);
                if (thread == 0 || pid.get(ValueLayout.JAVA_INT, 0) != (int) ProcessHandle.current().pid()) {
                    continue;                                       // someone else's window with the same title
                }
                int ignored = (int) setAttribute.invokeExact(window, USE_DARK_MODE, mode, 4);
                int result = (int) setAttribute.invokeExact(window, CAPTION_COLOR, caption, 4);
                ignored = (int) setAttribute.invokeExact(window, TEXT_COLOR, text, 4);
                if (result == 0) {
                    painted++;
                }
            }
        } catch (Throwable unavailable) {
            return 0;                                               // cosmetic only: never stop the app for it
        }
    }

    /** Windows writes a colour as 0x00BBGGRR. */
    static int colorRef(Color c) {
        int r = (int) Math.round(c.getRed() * 255);
        int g = (int) Math.round(c.getGreen() * 255);
        int b = (int) Math.round(c.getBlue() * 255);
        return b << 16 | g << 8 | r;
    }
}
