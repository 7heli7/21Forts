package com.gurennya.twentyoneforts.core.economy;

import java.util.Locale;

public final class EconomyAmounts {

    public static final long UNITS_PER_COIN = 100L;

    private EconomyAmounts() {}

    public static long fromMajor(double amount) {
        if (!Double.isFinite(amount) || amount <= 0.0) return 0L;
        return Math.round(amount * UNITS_PER_COIN);
    }

    public static double toMajor(long cents) {
        return cents / (double) UNITS_PER_COIN;
    }

    public static String format(long cents) {
        return String.format(Locale.ROOT, "%.2f", toMajor(cents));
    }
}