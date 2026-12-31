package com.nablzz.addons.flint.logic;

import com.nablzz.addons.flint.path.Pos;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Counts the blocks that went after a block was mined. The neighbours are looked at a moment later, when the server has
 * sent them. A block that was only hit once and left ("instant mining") is counted the same way, and when too many of
 * those are still there it says so.
 */
public final class Mined {
    /** The server needs about this long to answer; after it the blocks are looked at. */
    public static final long WAIT_MS = 500;
    /** Of this many hit blocks more than half have to go, else instant mining rests for a while. */
    private static final int SAMPLE = 12;
    private static final long REST_MS = 30_000;

    private record Batch(Pos hit, Set<Pos> around, long at) {}

    /** Hit blocks that were counted already, as a neighbour of an earlier one. */
    private final Set<Pos> counted = new HashSet<>();

    private final List<Batch> waiting = new ArrayList<>();
    private int hits, missed;
    private long restUntil;

    /** Forgets the blocks of the last lobby. Whether instant mining works stays known. */
    public void clear() {
        waiting.clear();
        counted.clear();
    }

    /** The target broke and was counted by the caller: {@code around} was gravel next to it. The set is copied. */
    public void broke(Pos target, Set<Pos> around, long now) {
        for (Batch b : waiting) b.around.remove(target);
        waiting.add(new Batch(null, new HashSet<>(around), now));
    }

    /** The target was hit once and we moved on without waiting for it to break. */
    public void hit(Pos target, Set<Pos> around, long now) {
        waiting.add(new Batch(target, new HashSet<>(around), now));
    }

    /** Looks at everything that has waited long enough. Returns how many blocks went; each is counted once. */
    public int settle(Predicate<Pos> gravel, long now) {
        int gone = 0;
        while (!waiting.isEmpty() && now - waiting.get(0).at >= WAIT_MS) {
            Batch b = waiting.remove(0);
            Set<Pos> all = new HashSet<>(b.around);
            if (b.hit != null) {
                if (!counted.remove(b.hit)) all.add(b.hit);
                judge(!gravel.test(b.hit), now);
            }
            for (Pos q : all) {
                if (gravel.test(q)) continue;
                gone++;
                for (Batch later : waiting) {
                    later.around.remove(q);
                    if (q.equals(later.hit)) counted.add(q);
                }
            }
        }
        return gone;
    }

    private void judge(boolean went, long now) {
        hits++;
        if (!went) missed++;
        if (hits < SAMPLE) return;
        if (missed * 2 > hits) restUntil = now + REST_MS;
        hits = missed = 0;
    }

    /** Whether hitting a block once is enough here, as far as we know. */
    public boolean instantWorks(long now) {
        return now >= restUntil;
    }
}
