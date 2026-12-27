package com.intermond.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DistancesTest {

    @Test
    void betweenTowns_isTheStraightLineTimes1_3() {
        assertThat(Distances.km("Sofia, BG", "Berlin, DE").orElseThrow()).isBetween(1650, 1780);
    }

    @Test
    void sameTown_isZeroKm() {
        assertThat(Distances.km("Sofia, BG", "Sofia, BG")).hasValue(0);
    }

    @Test
    void aliasesAndLetterCaseCountAsTheSameTown() {
        assertThat(Distances.km("Rousse, BG", "ruse, bg")).hasValue(0);
    }

    @Test
    void unknownOrBlankPlaces_haveNoDistance() {
        assertThat(Distances.km("Atlantis, XX", "Sofia, BG")).isEmpty();
        assertThat(Distances.km("Sofia, BG", "Atlantis, XX")).isEmpty();
        assertThat(Distances.km(null, "Sofia, BG")).isEmpty();
        assertThat(Distances.km(" ", "Sofia, BG")).isEmpty();
        assertThat(Distances.km("Sofia, BG", null)).isEmpty();
    }
}
