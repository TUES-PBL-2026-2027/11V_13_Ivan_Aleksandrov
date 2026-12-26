package com.intermond.domain;

import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;

/** One of our trucks, with its plate, place and whether it is free. */
@Entity
@Table(name = "trucks")
public class Truck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Embedded
    private TruckDetails details;

    private String updatedBy;

    private OffsetDateTime updatedAt;

    @Version
    private int version;

    protected Truck() {
    }

    public Truck(TruckDetails details, String updatedBy) {
        update(details, updatedBy);
    }

    public void update(TruckDetails details, String updatedBy) {
        this.details = details;
        this.updatedBy = updatedBy;
        this.updatedAt = OffsetDateTime.now();
    }

    public Integer getId() {
        return id;
    }

    public TruckDetails getDetails() {
        return details;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public int getVersion() {
        return version;
    }
}
