package pomodoro.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Lays out a day: fixed blocks stay where they are, focus sessions and breaks fill the gaps between them.
 *
 * <p>Pure function, no printing and no clock: the caller passes the current time. It follows the
 * design's {@code build()} and adds re-planning. Blocks the user has already started are passed in
 * as {@code committed} with their real times (a running block with its projected end, including any
 * extra minutes the user added). They are kept as they are, and everything after them is laid out
 * again from where they end, or from {@code now} if that is later. That is how added time, or time
 * spent waiting on the break prompt, delays the rest of the day.
 *
 * <p>Fixed blocks never move on their own; the user can move one for today ({@link DayAdjustments#moved()}).
 * A committed block that runs into one overlaps it.
 *
 * <p>To use a gap well, in this order:
 * <ol>
 *   <li>Full sessions go in first, with the usual breaks.
 *   <li>If shorter breaks (down to half, at least 5 minutes) let one more full session fit, the
 *       short breaks in that gap shrink just enough.
 *   <li>A leftover of at least half a session (at least 15 minutes) at the end of a gap becomes a
 *       shortened session. It counts as a session, but only fills slots that full sessions could
 *       not fill, so it never displaces one.
 * </ol>
 */
public final class Planner {
    /** The wake-up block in the timetable. */
    public static final int WAKE_BLOCK = 20;
    /** The first session starts this long after waking up. */
    public static final int FIRST_SESSION_AFTER_WAKE = 60;
    /** A shortened session is never shorter than this. */
    public static final int MIN_SHORTENED_SESSION = 15;
    /** Short breaks never shrink below this (or below their own length if that is shorter). */
    public static final int MIN_SHRUNK_BREAK = 5;

    private Planner() {}

    public static Plan plan(DayConfig cfg, DayAdjustments adj, List<Block> committed, int now) {
        return plan(cfg, adj, committed, Set.of(), now);
    }

    /**
     * Like the four-argument version, and {@code skipped} holds the {@link Block#key() keys} of committed
     * blocks the user skipped. A skipped session owes no break and does not count towards a unit, so the
     * next block starts right away instead of after a break nobody earned.
     */
    public static Plan plan(DayConfig cfg, DayAdjustments adj, List<Block> committed, Set<String> skipped, int now) {
        Goal goal = cfg.goals().get(adj.dayType());
        int target = goal.core() + (adj.dropStretch() ? 0 : goal.stretch());

        Plan fullOnly = layoutDay(cfg, adj, committed, skipped, now, goal.core(), target, 0);
        int shortenedSlots = target - fullOnly.placed();
        return shortenedSlots > 0 ? layoutDay(cfg, adj, committed, skipped, now, goal.core(), target, shortenedSlots) : fullOnly;
    }

    private static Plan layoutDay(DayConfig cfg, DayAdjustments adj, List<Block> committed, Set<String> skipped,
            int now, int core, int target, int shortenedSlots) {
        // with a start time the day begins there, or at the first block actually started, or now: whichever is latest
        int dayStart = adj.startAt() == null ? adj.wake()
                : Math.max(adj.startAt(), committed.isEmpty() ? now : committed.getFirst().start());
        List<Anchor> anchors = anchors(cfg, adj, dayStart);

        List<Block> out = new ArrayList<>();
        for (Anchor a : anchors) {
            out.add(a.block());
        }
        if (adj.startAt() == null) {
            out.add(new Block(BlockKind.WAKE, "Wake up", adj.wake(), adj.wake() + WAKE_BLOCK, 0, false, false, false));
        }
        out.addAll(committed);

        Packer packer = new Packer(cfg, core, target, lastSession(committed), shortenedSlots, adj.sessionLengths());
        int cursor;
        int streak = 0;
        boolean breakDue = false;
        if (committed.isEmpty()) {
            cursor = adj.startAt() == null
                    ? Math.max(adj.wake() + FIRST_SESSION_AFTER_WAKE + adj.lateMinutes(), now)
                    : Math.max(dayStart + adj.lateMinutes(), now);
        } else {
            Block last = committed.getLast();
            cursor = Math.max(last.end(), now);
            breakDue = last.kind() == BlockKind.FOCUS && !skipped.contains(last.key());
            streak = streakAtEnd(committed, skipped, anchors);
            // the user was away long enough for a fixed block to pass: no break is owed, and the unit starts over
            if (fixedBlockPassed(anchors, last.end(), cursor)) {
                breakDue = false;
                streak = 0;
            }
        }

        for (Anchor a : anchors) {
            int limit = Math.min(a.start(), cfg.finishBy());
            if (limit > cursor) {
                out.addAll(packer.pack(cursor, limit, streak, breakDue, a.start() < cfg.finishBy()));
                breakDue = false;
            }
            int free = a.end() + a.buffer();
            if (free > cursor) {
                cursor = free;
                streak = 0;
                breakDue = false;
            }
        }
        out.addAll(packer.pack(cursor, cfg.finishBy(), streak, breakDue, false));

        out.sort(Comparator.comparingInt(Block::start));
        return new Plan(out, packer.sessions, core);
    }

    /** Fixed blocks of the day, ordered by start. */
    private static List<Anchor> anchors(DayConfig cfg, DayAdjustments adj, int dayStart) {
        boolean fromStart = adj.startAt() != null;
        List<Anchor> anchors = new ArrayList<>();
        for (Meal m : cfg.meals()) {
            int start = adj.startOf(m.id(), m.start());
            int end = start + m.length();
            boolean over = fromStart ? end <= dayStart : start < dayStart;
            boolean skipped = adj.skippedMeals().contains(m.id()) || over;
            if (!skipped) {
                anchors.add(new Anchor(BlockKind.MEAL, m.title(), start, end, cfg.buffer()));
            }
        }
        int gymStart = adj.startOf(DayAdjustments.GYM, cfg.gym().start());
        int gymEnd = gymStart + cfg.gym().length();
        if (cfg.gym().on() && !(fromStart && gymEnd <= dayStart)) {
            anchors.add(new Anchor(BlockKind.GYM, "Gym", gymStart, gymEnd, cfg.buffer()));
        }
        for (FixedEvent e : adj.events()) {
            if (fromStart && e.end() <= dayStart) {
                continue;
            }
            anchors.add(new Anchor(BlockKind.EVENT, e.name(), e.start(), e.end(), 0));
        }
        if (cfg.leisure().on()) {
            Integer typeStart = adj.dayType().leisureStart();
            int start = typeStart == null ? cfg.leisure().start() : Math.min(cfg.leisure().start(), typeStart);
            int end = cfg.leisure().end();
            Integer movedTo = adj.moved().get(DayAdjustments.LEISURE);
            if (movedTo != null) {                  // moved by hand: the same length, somewhere else
                end = Math.min(24 * 60, movedTo + (end - start));
                start = movedTo;
            }
            if (end > start) {
                anchors.add(new Anchor(BlockKind.LEISURE, "Leisure", start, end, 0));
            }
        }
        anchors.sort(Comparator.comparingInt(Anchor::start));
        return anchors;
    }

    /** True when a fixed block started before {@code until} and ends after {@code since}. */
    private static boolean fixedBlockPassed(List<Anchor> anchors, int since, int until) {
        return until > since && anchors.stream().anyMatch(a -> a.start() < until && a.end() > since);
    }

    private static int lastSession(List<Block> committed) {
        int last = 0;
        for (Block b : committed) {
            if (b.kind() == BlockKind.FOCUS) {
                last = Math.max(last, b.session());
            }
        }
        return last;
    }

    /** Focus blocks in a row at the end of the committed list; a fixed block between two of them restarts the count. */
    private static int streakAtEnd(List<Block> committed, Set<String> skipped, List<Anchor> anchors) {
        int streak = 0;
        int previousEnd = Integer.MIN_VALUE;
        for (Block b : committed) {
            final int gapStart = previousEnd;
            if (anchors.stream().anyMatch(a -> a.start() < b.start() && a.end() > gapStart)) {
                streak = 0;
            }
            if (b.kind() == BlockKind.FOCUS && !skipped.contains(b.key())) {
                streak++;
            }
            previousEnd = b.end();
        }
        return streak;
    }

    private record Anchor(BlockKind kind, String title, int start, int end, int buffer) {
        Block block() {
            return new Block(kind, title, start, end, 0, false, false, false);
        }
    }

    /** What one try at filling a gap produced. {@code full} counts the unshortened sessions in it. */
    private record Layout(List<Block> blocks, int sessions, int full, int shortened) {}

    /** Fills gaps with sessions and breaks, numbering sessions as it goes. */
    private static final class Packer {
        private final DayConfig cfg;
        private final int core;
        private final int target;
        private int shortenedSlots;
        private boolean beforeFixed;   // the gap being filled ends at a meal, the gym, an event or leisure
        private final java.util.Map<Integer, Integer> lengths;
        int sessions;

        Packer(DayConfig cfg, int core, int target, int sessions, int shortenedSlots,
                java.util.Map<Integer, Integer> lengths) {
            this.lengths = lengths;
            this.cfg = cfg;
            this.core = core;
            this.target = target;
            this.sessions = sessions;
            this.shortenedSlots = shortenedSlots;
        }

        /**
         * Fills [from, to) and returns the blocks. {@code streak} is how many sessions came in a row
         * just before; {@code breakDue} means the session before {@code from} still needs its break.
         */
        List<Block> pack(int from, int to, int streak, boolean breakDue, boolean beforeFixed) {
            this.beforeFixed = beforeFixed;
            Layout best = layout(from, to, streak, breakDue, cfg.shortBreak());

            int tightest = Math.min(cfg.shortBreak(), Math.max(MIN_SHRUNK_BREAK, cfg.shortBreak() / 2));
            if (tightest < cfg.shortBreak()) {
                Layout tight = layout(from, to, streak, breakDue, tightest);
                if (tight.full() > best.full()) {
                    // shrink the breaks only as far as needed: the longest break that still gains the session
                    for (int len = cfg.shortBreak() - 1; len >= tightest; len--) {
                        Layout tryLen = layout(from, to, streak, breakDue, len);
                        if (tryLen.full() == tight.full()) {
                            best = tryLen;
                            break;
                        }
                    }
                }
            }

            sessions = best.sessions();
            shortenedSlots -= best.shortened();
            return best.blocks();
        }

        private Layout layout(int from, int to, int streak, boolean breakDue, int shortBreak) {
            List<Block> blocks = new ArrayList<>();
            int n = sessions;
            int cur = from;
            int full = 0;
            if (breakDue && n < target) {
                cur = addBreak(blocks, cur, to, streak, n, shortBreak);
            }
            while (n < target && cur + lengthOf(n + 1) <= to) {
                n++;
                streak++;
                full++;
                int length = lengthOf(n);
                blocks.add(session(n, cur, cur + length, length < cfg.focus()));
                cur += length;
                if (n < target) {
                    cur = addBreak(blocks, cur, to, streak, n, shortBreak);
                }
            }

            // a break right before a fixed block is redundant: that block is the rest, so the time is given back
            if (beforeFixed && !blocks.isEmpty()
                    && (blocks.getLast().kind() == BlockKind.BREAK || blocks.getLast().kind() == BlockKind.LONG_BREAK)) {
                cur = blocks.removeLast().start();
            }

            int shortened = 0;
            int left = to - cur;
            if (n < target && shortenedSlots > 0 && left >= minShortened() && left < cfg.focus()) {
                n++;
                shortened = 1;
                blocks.add(session(n, cur, to, true));
            }
            return new Layout(blocks, n, full, shortened);
        }

        /** A session's length: what the user set for it by hand, else the usual focus length. */
        private int lengthOf(int session) {
            return lengths.getOrDefault(session, cfg.focus());
        }

        private int minShortened() {
            return Math.max(MIN_SHORTENED_SESSION, cfg.focus() / 2);
        }

        private Block session(int number, int start, int end, boolean shortened) {
            return new Block(BlockKind.FOCUS, "Focus · Session " + number, start, end, number,
                    number > core, cfg.peak().contains(start), shortened);
        }

        /** The long break if it is due and fits, else the short one if it fits, else none. */
        private int addBreak(List<Block> blocks, int cur, int to, int streak, int session, int shortBreak) {
            boolean useLong = streak % cfg.sessionsPerUnit() == 0;
            int length = useLong ? cfg.longBreak() : shortBreak;
            if (cur + length > to) {
                useLong = false;
                length = shortBreak;
            }
            if (length == 0 || cur + length > to) {
                return cur;
            }
            blocks.add(new Block(useLong ? BlockKind.LONG_BREAK : BlockKind.BREAK,
                    useLong ? "Long break" : "Break", cur, cur + length, session, false, false, false));
            return cur + length;
        }
    }
}
