package com.intermond.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** A Microsoft Graph webhook subscription for one user's inbox, sent items or OneDrive. */
@Entity
@Table(name = "subscriptions")
public class Subscription {

    @Id
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;

    private String resource;

    private OffsetDateTime expiresAt;

    protected Subscription() {
    }

    public Subscription(String id, User user, String resource, OffsetDateTime expiresAt) {
        this.id = id;
        this.user = user;
        this.resource = resource;
        this.expiresAt = expiresAt;
    }

    public void renewUntil(OffsetDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public String getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getResource() {
        return resource;
    }

    public OffsetDateTime getExpiresAt() {
        return expiresAt;
    }
}
