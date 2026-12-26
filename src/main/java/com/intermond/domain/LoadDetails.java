package com.intermond.domain;

import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Also the edit form, and what the AI read from a sentence; a null field then means "not mentioned". */
@Embeddable
public record LoadDetails(@NotBlank String client, Boolean contract, @NotBlank String origin, @NotBlank String destination,
        LocalDate pickupOn, @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal weightKg,
        @NotNull LoadStatus status, String note) {

    public LoadDetails over(LoadDetails current) {
        if (current == null) {
            return this;
        }
        return new LoadDetails(pick(client, current.client), pick(contract, current.contract),
                pick(origin, current.origin), pick(destination, current.destination), pick(pickupOn, current.pickupOn),
                pick(weightKg, current.weightKg), pick(status, current.status), pick(note, current.note));
    }

    public LoadDetails with(LoadStatus status) {
        return new LoadDetails(client, contract, origin, destination, pickupOn, weightKg, status, note);
    }

    private static <T> T pick(T value, T fallback) {
        return value != null ? value : fallback;
    }
}
