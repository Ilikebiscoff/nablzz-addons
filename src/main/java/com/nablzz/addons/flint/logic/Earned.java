package com.nablzz.addons.flint.logic;

/** Coins for the flint of this session, each piece at the price of the moment it was mined. */
public final class Earned {
    public static final String[] SELL_AS = {"Best price", "Flint", "Enchanted Flint"};
    /** Flint in one Enchanted Flint. */
    private static final int ENCHANTED = 160;

    private double coins, unpriced;

    /** Coins for one flint, 0 while no price is known. */
    public static double price(int sellAs, double flint, double enchanted) {
        double e = enchanted / ENCHANTED;
        return sellAs == 1 ? flint : sellAs == 2 ? e : Math.max(flint, e);
    }

    /** Flint mined before the first price came waits for it. */
    public void add(double flint, double price) {
        unpriced += flint;
        if (price <= 0) return;
        coins += unpriced * price;
        unpriced = 0;
    }

    public double coins() {
        return coins;
    }

    /** -1 when it is too early to say. */
    public double perHour(long ms) {
        return ms < 60_000 ? -1 : coins * 3_600_000 / ms;
    }
}
