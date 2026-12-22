package com.intermond.domain;

import java.math.BigDecimal;

/** Freight load fields read from an email, unconfirmed. A field the model was unsure about is null. */
public record LoadData(String company, String origin, String destination, BigDecimal loadKg) {
}
