package com.intermond.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An installation-wide key/value setting, such as our own company name. */
@Entity
@Table(name = "settings")
public class Setting {

    public static final String OUR_COMPANY = "our_company";

    public static final String PRICE_TOLERANCE = "price_tolerance";

    @Id
    private String key;

    private String value;

    protected Setting() {
    }

    public Setting(String key, String value) {
        this.key = key;
        this.value = value;
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }
}
