package pomodoro.ui;

/**
 * The entry point of the packaged app. Java refuses to start a class that extends {@code Application}
 * from the plain class path ("JavaFX runtime components are missing"), so this one only passes on.
 */
public final class Launcher {
    private Launcher() {}

    public static void main(String[] args) {
        App.main(args);
    }
}
