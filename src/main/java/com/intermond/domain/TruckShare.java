package com.intermond.domain;

import java.math.BigDecimal;

/** The part of a 24 t truck that a load fills. A part pays more than its share, so the share is (kg / 24 t)^0.6. */
public final class TruckShare {

    private static final double FULL_KG = 24000;

    private TruckShare() {
    }

    /** Between 0.25 and 1. Null weight counts as a full truck. */
    public static double of(BigDecimal weightKg) {
        if (weightKg == null) {
            return 1;
        }
        double share = Math.pow(weightKg.doubleValue() / FULL_KG, 0.6);
        return Math.min(1, Math.max(0.25, share));
    }
}
