package pomodoro.core;

/**
 * One block of the day, in minutes since midnight.
 *
 * @param session the focus session number; for a break, the session it follows; 0 for fixed blocks
 * @param stretch a bonus session that is dropped first when time is short (focus blocks only)
 * @param peak    starts inside the user's sharpest hours (focus blocks only)
 * @param shortened a session cut short to fill a gap before a fixed block (focus blocks only)
 */
public record Block(BlockKind kind, String title, int start, int end, int session, boolean stretch, boolean peak,
        boolean shortened) {

    public Block {
        if (end < start) {
            throw new IllegalArgumentException("block ends before it starts: " + title);
        }
    }

    public int duration() {
        return end - start;
    }

    public boolean isTimed() {
        return kind.isTimed();
    }

    /** Id of a timer block that stays the same across re-plans: "f3" is session 3, "b3" the break after it. */
    public String key() {
        return switch (kind) {
            case FOCUS -> "f" + session;
            case BREAK, LONG_BREAK -> "b" + session;
            default -> "";
        };
    }
}
