package com.intermond.domain;

import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** A load we carry, or a load we want a truck for. */
@Entity
@Table(name = "loads")
public class Load {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Embedded
    private LoadDetails details;

    private BigDecimal targetPrice;

    private String updatedBy;

    private OffsetDateTime updatedAt;

    @Version
    private int version;

    protected Load() {
    }

    public Load(LoadDetails details, String updatedBy) {
        update(details, updatedBy);
    }

    public void update(LoadDetails details, String updatedBy) {
        this.details = stored(details);
        this.updatedBy = updatedBy;
        this.updatedAt = OffsetDateTime.now();
    }

    public void setTargetPrice(BigDecimal targetPrice) {
        this.targetPrice = targetPrice;
    }

    /** A contract is stored as yes or no, never as unknown. */
    private static LoadDetails stored(LoadDetails d) {
        if (d.contract() != null) {
            return d;
        }
        return new LoadDetails(d.client(), false, d.origin(), d.destination(), d.pickupOn(), d.weightKg(), d.status(),
                d.note());
    }

    public Integer getId() {
        return id;
    }

    public LoadDetails getDetails() {
        return details;
    }

    public BigDecimal getTargetPrice() {
        return targetPrice;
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
