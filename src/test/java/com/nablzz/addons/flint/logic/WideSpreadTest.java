package com.nablzz.addons.flint.logic;

import com.nablzz.addons.flint.path.Pos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WideSpreadTest {
    @Test
    void countsCornersToo() {
        assertEquals(26, Spread.around(new Pos(0, 0, 0), p -> true));
        assertEquals(1, Spread.around(new Pos(0, 0, 0), p -> p.equals(new Pos(1, 1, 1))));
    }

    @Test
    void staysAwayFromFreshHits() {
        Pos p = new Pos(0, 0, 0);
        assertEquals(1, Spread.apart(p, List.of()), 1e-9);
        assertEquals(1, Spread.apart(p, List.of(new Pos(3, 0, 0))), 1e-9);
        assertTrue(Spread.apart(p, List.of(new Pos(1, 1, 0))) < Spread.apart(p, List.of(new Pos(2, 0, 0))));
    }

    @Test
    void learnsHowManyGoAtOnce() {
        Mined m = new Mined();
        for (int i = 0; i < 14; i++) m.went(7);
        assertEquals(0, m.perBreak(), 1e-9); // too few to tell
        for (int i = 0; i < 20; i++) m.went(i % 3 == 0 ? 14 : 7);
        assertEquals(7, m.perBreak(), 1e-9);
    }
}
