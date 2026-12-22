package com.intermond.infrastructure.zeron;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MockZeronGatewayTest {

    private final MockZeronGateway zeron = new MockZeronGateway();

    @Test
    void sameReport_alwaysHasTheSameNumbers_andAnotherOneDiffers() {
        assertThat(zeron.report("a/b")).isEqualTo(zeron.report("a/b"));
        assertThat(zeron.report("a/b").rows()).hasSize(5).isNotEqualTo(zeron.report("c/b").rows());
    }
}
