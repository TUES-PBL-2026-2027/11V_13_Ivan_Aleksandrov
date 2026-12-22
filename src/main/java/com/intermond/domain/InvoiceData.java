package com.intermond.domain;

import java.math.BigDecimal;

/** Invoice fields read from an email, unconfirmed. A field the model was unsure about is null. */
public record InvoiceData(String company, BigDecimal amount) {
}
