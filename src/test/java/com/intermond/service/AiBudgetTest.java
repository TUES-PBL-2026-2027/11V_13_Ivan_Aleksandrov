package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class AiBudgetTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2027-01-04T10:00:00Z"));
    private final AiBudget budget = new AiBudget(clock());

    @Test
    void allowsTwoHundredRequestsADay_thenStops() {
        for (int i = 0; i < 200; i++) {
            assertThat(budget.take()).isTrue();
        }
        assertThat(budget.take()).isFalse();
    }

    @Test
    void startsAgainTheNextDay() {
        for (int i = 0; i < 200; i++) {
            budget.take();
        }

        now.set(Instant.parse("2027-01-05T08:00:00Z"));

        assertThat(budget.take()).isTrue();
    }

    private Clock clock() {
        return new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };
    }
}
