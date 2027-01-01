package com.nablzz.addons.flint.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AimPointTest {
    private static final double[] AHEAD = {0, 0, 1};

    @Test
    void staysWhereTheCrosshairIs() {
        double[] p = AimPoint.onSide(new double[]{0.2, -0.1, 3}, 2, AHEAD, 0.1)[0];
        assertArrayEquals(new double[]{0, 0, 3}, p, 1e-6);
    }

    @Test
    void takesTheNearEdgeAndNotTheMiddle() {
        double[] mid = {2, 0, 3};
        double[][] all = AimPoint.onSide(mid, 2, AHEAD, 0.1);
        assertArrayEquals(new double[]{1.6, 0, 3}, all[0], 0.03);
        assertTrue(AimPoint.off(AHEAD, all[0]) < AimPoint.off(AHEAD, mid) - 4);
        for (int i = 2; i < all.length; i++) assertTrue(AimPoint.off(AHEAD, all[i - 1]) <= AimPoint.off(AHEAD, all[i]));
    }

    @Test
    void neverLeavesTheSide() {
        for (int axis = 0; axis < 3; axis++)
            for (double yaw = 0; yaw < 6.3; yaw += 0.3) {
                double[] mid = {1.5, -1, 2};
                for (double[] p : AimPoint.onSide(mid, axis, new double[]{Math.sin(yaw), 0.3, Math.cos(yaw)}, 0.1))
                    for (int i = 0; i < 3; i++) assertEquals(mid[i], p[i], i == axis ? 1e-9 : 0.4 + 1e-9);
            }
    }
}
