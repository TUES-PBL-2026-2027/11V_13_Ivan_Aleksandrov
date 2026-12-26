package com.intermond.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** A person who signed in with a Microsoft account, identified by the stable Entra object id. */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private String entraOid;

    private String displayName;

    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    private boolean manager;

    protected User() {
    }

    public User(String entraOid, String displayName) {
        this.entraOid = entraOid;
        this.displayName = displayName;
    }

    public Integer getId() {
        return id;
    }

    public String getEntraOid() {
        return entraOid;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void rename(String displayName) {
        this.displayName = displayName;
    }

    public boolean isManager() {
        return manager;
    }

    public void setManager(boolean manager) {
        this.manager = manager;
    }
}
