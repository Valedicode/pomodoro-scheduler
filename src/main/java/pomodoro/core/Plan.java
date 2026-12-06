package pomodoro.core;

import java.util.List;

/**
 * A planned day.
 *
 * @param blocks     every block, ordered by start time
 * @param placed     sessions in the plan, including ones already done or skipped
 * @param coreTarget core sessions wanted today
 */
public record Plan(List<Block> blocks, int placed, int coreTarget) {

    public Plan {
        blocks = List.copyOf(blocks);
    }

    public int coreSessions() {
        return Math.min(coreTarget, placed);
    }

    public int stretchSessions() {
        return placed - coreSessions();
    }

    /** False when fewer sessions fit than the core goal asks for: the UI shows a warning. */
    public boolean fitsCore() {
        return placed >= coreTarget;
    }

    /** The blocks the timer walks through, in order. */
    public List<Block> queue() {
        return blocks.stream().filter(Block::isTimed).toList();
    }
}
