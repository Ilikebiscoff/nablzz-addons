package com.nablzz.addons.flint.logic;

import com.nablzz.addons.flint.path.Pos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MinedTest {
    @Test
    void instantMiningRestsWhenBlocksStay() {
        Mined m = new Mined();
        for (int i = 0; i < 12; i++) m.hit(new Pos(i, 0, 0), 0);
        m.settle(p -> true, Mined.WAIT_MS - 1);
        assertTrue(m.instantWorks(1000));
        m.settle(p -> true, 1000);
        assertFalse(m.instantWorks(1000));
        assertTrue(m.instantWorks(31_000));
        for (int i = 0; i < 12; i++) m.hit(new Pos(i, 0, 0), 40_000);
        m.settle(p -> false, 41_000);
        assertTrue(m.instantWorks(41_000));
    }

    @Test
    void fallingGravelIsNotMined() {
        Mined m = new Mined();
        assertEquals(10, m.mined(100, 90));
        assertEquals(-3, m.mined(90, 93)); // three were in the air
        assertEquals(0, m.mined(93, 120)); // grew back
        assertEquals(5, m.mined(120, 115));
    }
}
