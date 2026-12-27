package com.intermond.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PriceSuggestionTest {

    private static final BigDecimal SUGGESTED = new BigDecimal("1500");
    private static final PriceSuggestion SUGGESTION = new PriceSuggestion(SUGGESTED, SUGGESTED, SUGGESTED, 3);

    @Test
    void target_isNeverWorseForUsThanTheOffer() {
        assertThat(target(OfferKind.LOAD, "1700")).isEqualByComparingTo("1700");
        assertThat(target(OfferKind.LOAD, "1300")).isEqualByComparingTo("1500");
        assertThat(target(OfferKind.TRUCK, "1300")).isEqualByComparingTo("1300");
        assertThat(target(OfferKind.TRUCK, "1700")).isEqualByComparingTo("1500");
        assertThat(target(OfferKind.LOAD, null)).isEqualByComparingTo("1500");
    }

    private static BigDecimal target(OfferKind kind, String price) {
        return SUGGESTION.targetFor(new OfferDetails(Board.OTHER, kind, "Acme", "Sofia, BG", "Berlin, DE", null, null,
                price == null ? null : new BigDecimal(price), null, null, null, null));
    }
}
