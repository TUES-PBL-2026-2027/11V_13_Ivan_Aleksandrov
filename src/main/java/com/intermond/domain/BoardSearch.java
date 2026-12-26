package com.intermond.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/** What we look for: loads for a truck, or trucks for a load. Destination, date and weight may be null. */
public record BoardSearch(OfferKind kind, String origin, String destination, LocalDate from, BigDecimal weightKg) {}
