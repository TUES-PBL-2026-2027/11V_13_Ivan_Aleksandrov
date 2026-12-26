package com.intermond.domain;

public enum TruckStatus {
    FREE, BUSY, SERVICE;

    /** Stored lower case, as the CHECK constraint on the column expects. */
    @jakarta.persistence.Converter(autoApply = true)
    public static class DbConverter extends LowerCaseEnumConverter<TruckStatus> {
        public DbConverter() {
            super(TruckStatus.class);
        }
    }
}
