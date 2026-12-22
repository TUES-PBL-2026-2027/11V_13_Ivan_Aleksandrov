package com.intermond.service;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

/** What the user confirmed. Each kind of email fills in only its own fields; the limits match the database. */
public record ConfirmationForm(
        @NotBlank String company,
        String newCompany,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal amount,
        String origin,
        String destination,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal loadKg) {
}
