package com.intermond.domain;

public enum DealStatus {
    OPEN, PRICE_CHECK, AGREED, DROPPED;

    /** Stored lower case, as the CHECK constraint on the column expects. */
    @jakarta.persistence.Converter(autoApply = true)
    public static class DbConverter extends LowerCaseEnumConverter<DealStatus> {
        public DbConverter() {
            super(DealStatus.class);
        }
    }
}
