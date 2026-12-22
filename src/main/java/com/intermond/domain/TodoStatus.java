package com.intermond.domain;

public enum TodoStatus {
    OPEN, DONE, DISMISSED;

    /** Stored lower case, as the CHECK constraint on todos.status expects. */
    @jakarta.persistence.Converter(autoApply = true)
    public static class DbConverter extends LowerCaseEnumConverter<TodoStatus> {
        public DbConverter() {
            super(TodoStatus.class);
        }
    }
}
