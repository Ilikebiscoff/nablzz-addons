package com.nablzz.addons.flint.logic;

import com.nablzz.addons.flint.path.Pos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MinedTest {
    private static final Pos A = new Pos(0, 0, 0), B = new Pos(1, 0, 0), C = new Pos(2, 0, 0);

    /** The crash of 3.1.1: the caller still used the set it had handed over. */
    @Test
    void callerMayChangeItsSet() {
        Mined m = new Mined();
        Set<Pos> around = new HashSet<>(Set.of(A, B, C));
        m.broke(new Pos(9, 9, 9), around, 0);
        around.clear();
        assertEquals(0, m.settle(p -> false, Mined.WAIT_MS - 1));
        assertEquals(3, m.settle(p -> {
            around.add(p);
            return false;
        }, Mined.WAIT_MS));
    }

    @Test
    void everyBlockCountsOnce() {
        Mined m = new Mined();
        m.hit(A, Set.of(B, C), 0);
        m.hit(B, Set.of(C), 10);
        m.broke(new Pos(9, 9, 9), Set.of(B, C), 20);
        assertEquals(2, m.settle(p -> p.equals(C), 1000)); // A and B went
        assertEquals(0, m.settle(p -> false, 2000));
    }

    @Test
    void instantMiningRestsWhenBlocksStay() {
        Mined m = new Mined();
        for (int i = 0; i < 12; i++) m.hit(new Pos(i, 0, 0), Set.of(), 0);
        m.settle(p -> true, 1000);
        assertFalse(m.instantWorks(1000));
        assertTrue(m.instantWorks(31_000));
        for (int i = 0; i < 12; i++) m.hit(new Pos(i, 0, 0), Set.of(), 40_000);
        m.settle(p -> false, 41_000);
        assertTrue(m.instantWorks(41_000));
    }
}
