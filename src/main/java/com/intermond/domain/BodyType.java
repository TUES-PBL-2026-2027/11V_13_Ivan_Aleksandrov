package com.intermond.domain;

public enum BodyType {
    TILT("Tilt"), BOX("Box"), REFRIGERATED("Refrigerated"), FLATBED("Flatbed"), TANKER("Tanker"), OTHER("Other");

    private final String label;

    BodyType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Stored lower case, as the CHECK constraint on offers.body_type expects. */
    @jakarta.persistence.Converter(autoApply = true)
    public static class DbConverter extends LowerCaseEnumConverter<BodyType> {
        public DbConverter() {
            super(BodyType.class);
        }
    }
}
