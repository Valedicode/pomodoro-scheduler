package pomodoro.session;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class InMemorySessionStoreTest {

    private static CompletedSession session(int n, boolean stretch, int focusSeconds) {
        return new CompletedSession(n, stretch, false, 0, focusSeconds, focusSeconds);
    }

    @Test
    void recordingTheSameSessionAgainReplacesIt() {
        InMemorySessionStore store = new InMemorySessionStore();

        store.record(session(1, false, 3000));
        store.record(session(1, false, 3300));

        assertEquals(1, store.completed());
        assertEquals(3300, store.focusSeconds());
    }

    @Test
    void countsCoreAndStretchSeparatelyAndKeepsSessionOrder() {
        InMemorySessionStore store = new InMemorySessionStore();
        store.record(session(7, true, 3000));
        store.record(session(2, false, 3000));
        store.record(session(1, false, 3000));

        assertEquals(3, store.completed());
        assertEquals(2, store.completedCore());
        assertEquals(1, store.completedStretch());
        assertEquals(java.util.List.of(1, 2, 7), store.sessions().stream().map(CompletedSession::session).toList());
    }

    @Test
    void clearForgetsEverything() {
        InMemorySessionStore store = new InMemorySessionStore();
        store.record(session(1, false, 3000));

        store.clear();

        assertEquals(0, store.completed());
        assertEquals(0, store.focusSeconds());
    }
}
