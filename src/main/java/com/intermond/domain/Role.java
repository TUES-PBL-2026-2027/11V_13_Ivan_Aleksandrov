package com.intermond.domain;

/** What an account may do, lowest first. A higher role includes the rights of the lower ones. */
public enum Role {
    EMPLOYEE("Employee"), CLIENT_ADMIN("Client-admin"), APP_MANAGER("App-manager");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** True when this role is the same as the other one or higher. */
    public boolean includes(Role other) {
        return compareTo(other) >= 0;
    }

    /** Stored lower case, as the CHECK constraint on the column expects. */
    @jakarta.persistence.Converter(autoApply = true)
    public static class DbConverter extends LowerCaseEnumConverter<Role> {
        public DbConverter() {
            super(Role.class);
        }
    }
}
