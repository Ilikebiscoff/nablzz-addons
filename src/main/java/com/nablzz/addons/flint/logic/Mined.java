package com.nablzz.addons.flint.logic;

import com.nablzz.addons.flint.path.Pos;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Keeps an eye on instant mining, and counts what was mined. With instant mining a block is hit once and left; a moment
 * later we look whether it went, and when too many stay, instant mining rests for a while.
 */
public final class Mined {
    /** The server needs about this long to answer; after it the blocks are looked at. */
    public static final long WAIT_MS = 500;
    /** Of this many hit blocks more than half have to go. */
    private static final int SAMPLE = 12;
    private static final long REST_MS = 30_000;

    private record Hit(Pos pos, long at) {}

    private final List<Hit> waiting = new ArrayList<>();
    private int hits, missed, lastGone;
    private long restUntil;

    /** Forgets the blocks of the last lobby. Whether instant mining works stays known. */
    public void clear() {
        waiting.clear();
        lastGone = 0;
    }

    /** The block was hit once and we moved on. Not for one with gravel on top: that falls into its place. */
    public void hit(Pos target, long now) {
        waiting.add(new Hit(target, now));
    }

    /** Looks at every hit block that has waited long enough. */
    public void settle(Predicate<Pos> gravel, long now) {
        while (!waiting.isEmpty() && now - waiting.get(0).at >= WAIT_MS) {
            hits++;
            if (gravel.test(waiting.remove(0).pos)) missed++;
            if (hits < SAMPLE) continue;
            if (missed * 2 > hits) restUntil = now + REST_MS;
            hits = missed = 0;
        }
    }

    private final java.util.ArrayDeque<Integer> sizes = new java.util.ArrayDeque<>();
    private double perBreak;

    /** So many blocks went in the same tick. */
    public void went(int blocks) {
        sizes.add(blocks);
        if (sizes.size() > 40) sizes.poll();
        if (sizes.size() < 15) return;
        // several hits can land in one tick, so not the average but a low one of them
        perBreak = sizes.stream().sorted().skip(sizes.size() / 4).findFirst().orElse(1);
    }

    /** Blocks that go with one hit as seen in the game, 0 before enough were seen. */
    public double perBreak() {
        return perBreak;
    }

    /** Whether hitting a block once is enough here, as far as we know. */
    public boolean instantWorks(long now) {
        return now >= restUntil;
    }

    /**
     * Blocks mined between two counts of the gravel around us. Falling gravel is missing in one count and back in the
     * next, so a rise takes back at most what the count before added; more than that is gravel that grew back.
     */
    public int mined(int before, int after) {
        int gone = before - after;
        if (gone < 0) gone = -Math.min(lastGone, -gone);
        lastGone = Math.max(0, gone);
        return gone;
    }
}
