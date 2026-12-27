package com.intermond.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TruckShareTest {

    @Test
    void fullTruckOrMore_isAWholeTruck_andUnknownWeightToo() {
        assertThat(TruckShare.of(null)).isEqualTo(1);
        assertThat(TruckShare.of(new BigDecimal("24000"))).isEqualTo(1);
        assertThat(TruckShare.of(new BigDecimal("50000"))).isEqualTo(1);
    }

    @Test
    void partLoad_paysMoreThanItsShare() {
        assertThat(TruckShare.of(new BigDecimal("12000"))).isCloseTo(0.66, org.assertj.core.data.Offset.offset(0.01));
        assertThat(TruckShare.of(new BigDecimal("6000"))).isCloseTo(0.435, org.assertj.core.data.Offset.offset(0.01));
    }

    @Test
    void verySmallLoad_pays_atLeastAQuarter() {
        assertThat(TruckShare.of(new BigDecimal("1000"))).isEqualTo(0.25);
    }
}
