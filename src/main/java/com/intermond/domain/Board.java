package com.intermond.domain;

public enum Board {
    TIMOCOM("TIMOCOM"), TRANS_EU("Trans.eu"), SPEDITOR_NET("Speditor.net"), OTHER("Other");

    private final String label;

    Board(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Stored lower case, as the CHECK constraint on offers.board expects. */
    @jakarta.persistence.Converter(autoApply = true)
    public static class DbConverter extends LowerCaseEnumConverter<Board> {
        public DbConverter() {
            super(Board.class);
        }
    }
}
