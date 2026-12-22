package com.intermond.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Values the user typed into a confirmation dialog and closed without saving, kept for later. */
@Entity
@Table(name = "pending_confirmations")
public class PendingConfirmation {

    @Id
    private String emailId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    private Email email;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, String> data;

    protected PendingConfirmation() {
    }

    public PendingConfirmation(Email email, Map<String, String> data) {
        this.email = email;
        this.data = Map.copyOf(data);
    }

    public void replace(Map<String, String> data) {
        this.data = Map.copyOf(data);
    }

    public Email getEmail() {
        return email;
    }

    public Map<String, String> getData() {
        return data;
    }
}
