package com.intermond.domain;

/** What the model decided an email is about. */
public enum MailKind {
    INVOICE, LOAD, UNRELATED;

    /** Stored lower case, as the CHECK constraint on emails.kind expects. */
    @jakarta.persistence.Converter(autoApply = true)
    public static class DbConverter extends LowerCaseEnumConverter<MailKind> {
        public DbConverter() {
            super(MailKind.class);
        }
    }
}
