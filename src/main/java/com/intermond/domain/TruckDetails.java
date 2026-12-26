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
public record TruckDetails(@NotBlank String plate, String type, @NotBlank String location, LocalDate freeFrom,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal capacityKg, @NotNull TruckStatus status, String note) {

    public TruckDetails over(TruckDetails current) {
        if (current == null) {
            return this;
        }
        return new TruckDetails(pick(plate, current.plate), pick(type, current.type), pick(location, current.location),
                pick(freeFrom, current.freeFrom), pick(capacityKg, current.capacityKg), pick(status, current.status),
                pick(note, current.note));
    }

    public TruckDetails with(TruckStatus status) {
        return new TruckDetails(plate, type, location, freeFrom, capacityKg, status, note);
    }

    private static <T> T pick(T value, T fallback) {
        return value != null ? value : fallback;
    }
}
