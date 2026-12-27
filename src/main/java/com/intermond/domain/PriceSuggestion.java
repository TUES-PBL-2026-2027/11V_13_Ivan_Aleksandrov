package com.intermond.domain;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

/** The price the price agent suggests for one offer: the middle, the middle half, and how many offers it is based on. */
@Embeddable
public record PriceSuggestion(BigDecimal price, BigDecimal priceLow, BigDecimal priceHigh, Integer similarOffers) {

    /** The target to propose: this price, or the offer's own price if that is already better for us. */
    public BigDecimal targetFor(OfferDetails offer) {
        if (offer.price() == null) {
            return price;
        }
        return offer.kind() == OfferKind.TRUCK ? price.min(offer.price()) : price.max(offer.price());
    }
}
