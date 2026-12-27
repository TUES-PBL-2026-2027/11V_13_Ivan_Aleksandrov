package com.intermond.domain;

import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.LocalDate;

@Embeddable
public record OfferDetails(@NotNull Board board, @NotNull OfferKind kind, @NotBlank String company, @NotBlank String origin,
        String destination, LocalDate availableOn, @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal weightKg,
        @Positive @Digits(integer = 10, fraction = 2) BigDecimal price, String contactName, String phone, @Email String email,
        BodyType bodyType) {}
