package com.intermond.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/** Collects extracted fields for storage, skipping the ones the model left empty. */
class Fields {

    private final Map<String, Object> values = new HashMap<>();

    Fields with(String name, String value) {
        if (value != null) {
            values.put(name, value);
        }
        return this;
    }

    /** Stored as plain text, so 1200000 is not shown as 1.2E6 after a round trip through JSON. */
    Fields with(String name, BigDecimal value) {
        return with(name, value == null ? null : value.toPlainString());
    }

    Map<String, Object> toMap() {
        return values;
    }
}
