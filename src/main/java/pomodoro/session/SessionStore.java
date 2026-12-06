package pomodoro.session;

import java.util.List;

/**
 * Where completed sessions are kept. Today that is memory only, lost on exit
 * ({@link InMemorySessionStore}); a file or database store can implement this later
 * without the timer or the UI changing.
 */
public interface SessionStore {

    /** Saves a session. One with the same session number replaces the earlier one (e.g. after extra time). */
    void record(CompletedSession session);

    /** Completed sessions, ordered by session number. */
    List<CompletedSession> sessions();

    void clear();

    default int completed() {
        return sessions().size();
    }

    default int completedCore() {
        return (int) sessions().stream().filter(s -> !s.stretch()).count();
    }

    default int completedStretch() {
        return (int) sessions().stream().filter(CompletedSession::stretch).count();
    }

    default int focusSeconds() {
        return sessions().stream().mapToInt(CompletedSession::focusSeconds).sum();
    }
}
