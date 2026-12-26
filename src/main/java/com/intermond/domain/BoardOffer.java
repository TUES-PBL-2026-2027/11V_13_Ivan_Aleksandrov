package com.intermond.domain;

/** Result of a board search. The external id stays the same when the same offer is found again. */
public record BoardOffer(String externalId, OfferDetails details) {}
