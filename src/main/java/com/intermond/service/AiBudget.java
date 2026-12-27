package com.intermond.service;

import java.time.Clock;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Counts the model requests of the offer agents per day, because every request costs money. */
@Component
public class AiBudget {

    static final int DAILY = 200;

    private final Clock clock;
    private LocalDate day;
    private int used;

    @Autowired
    public AiBudget() {
        this(Clock.systemDefaultZone());
    }

    AiBudget(Clock clock) {
        this.clock = clock;
    }

    /** True if one more request may be made today. */
    public synchronized boolean take() {
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(day)) {
            day = today;
            used = 0;
        }
        if (used >= DAILY) {
            return false;
        }
        used++;
        return true;
    }
}
