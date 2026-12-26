package com.intermond.domain;

public enum OfferKind {
    LOAD, TRUCK;

    /** Stored lower case, as the CHECK constraint on the column expects. */
    @jakarta.persistence.Converter(autoApply = true)
    public static class DbConverter extends LowerCaseEnumConverter<OfferKind> {
        public DbConverter() {
            super(OfferKind.class);
        }
    }
}
