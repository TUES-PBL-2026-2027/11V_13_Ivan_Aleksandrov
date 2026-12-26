package com.intermond.domain;

import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An offer found on a load board, or pasted in by an employee. */
@Entity
@Table(name = "offers")
public class Offer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private String externalId;

    @Embedded
    private OfferDetails details;

    private boolean dismissed;

    protected Offer() {
    }

    public Offer(BoardOffer found) {
        this.externalId = found.externalId();
        this.details = found.details();
    }

    public void refresh(OfferDetails details) {
        this.details = details;
    }

    public void dismiss() {
        this.dismissed = true;
    }

    public Integer getId() {
        return id;
    }

    public String getExternalId() {
        return externalId;
    }

    public OfferDetails getDetails() {
        return details;
    }

    public boolean isDismissed() {
        return dismissed;
    }
}
