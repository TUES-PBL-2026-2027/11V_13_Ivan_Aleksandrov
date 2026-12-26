package com.intermond.domain;

public enum LoadStatus {
    OPEN, ASSIGNED, DONE;

    /** Stored lower case, as the CHECK constraint on the column expects. */
    @jakarta.persistence.Converter(autoApply = true)
    public static class DbConverter extends LowerCaseEnumConverter<LoadStatus> {
        public DbConverter() {
            super(LoadStatus.class);
        }
    }
}
