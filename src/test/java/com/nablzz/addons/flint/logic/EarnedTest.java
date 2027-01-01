package com.nablzz.addons.flint.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EarnedTest {
    @Test
    void picksThePriceAskedFor() {
        assertEquals(6, Earned.price(0, 4, 960), 1e-9);
        assertEquals(4, Earned.price(1, 4, 960), 1e-9);
        assertEquals(6, Earned.price(2, 4, 960), 1e-9);
        assertEquals(4, Earned.price(0, 4, 0), 1e-9);
    }

    @Test
    void flintWaitsForThePriceAndKeepsIt() {
        Earned e = new Earned();
        e.add(100, 0);
        assertEquals(0, e.coins(), 1e-9);
        e.add(50, 4);
        assertEquals(600, e.coins(), 1e-9);
        e.add(10, 2); // a lower price later takes nothing back
        assertEquals(620, e.coins(), 1e-9);
        assertEquals(1240, e.perHour(1_800_000), 1e-9);
        assertEquals(-1, e.perHour(5000), 1e-9);
    }
}
