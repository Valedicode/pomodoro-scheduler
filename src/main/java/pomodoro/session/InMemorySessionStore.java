package pomodoro.session;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Keeps sessions for the lifetime of the app. */
public final class InMemorySessionStore implements SessionStore {
    private final Map<Integer, CompletedSession> bySession = new TreeMap<>();

    @Override
    public void record(CompletedSession session) {
        bySession.put(session.session(), session);
    }

    @Override
    public List<CompletedSession> sessions() {
        return List.copyOf(bySession.values());
    }

    @Override
    public void clear() {
        bySession.clear();
    }
}
