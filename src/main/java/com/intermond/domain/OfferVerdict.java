package com.intermond.domain;

/** The AI's verdict on one offer; index counts from 0. */
public record OfferVerdict(int index, boolean interesting, String reason) {
}
