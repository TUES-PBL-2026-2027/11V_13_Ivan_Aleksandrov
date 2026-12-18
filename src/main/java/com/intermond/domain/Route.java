package com.intermond.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** A freight load confirmed by the user. The source email is optional (manual entries have none). */
@Entity
@Table(name = "routes")
public class Route {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY)
    private Email email;

    private String origin;

    private String destination;

    private BigDecimal loadKg;

    protected Route() {
    }

    public Route(Company company, Email email, String origin, String destination, BigDecimal loadKg) {
        this.company = company;
        this.email = email;
        this.origin = origin;
        this.destination = destination;
        this.loadKg = loadKg;
    }

    public Integer getId() {
        return id;
    }

    public Company getCompany() {
        return company;
    }

    public String getOrigin() {
        return origin;
    }

    public String getDestination() {
        return destination;
    }

    public BigDecimal getLoadKg() {
        return loadKg;
    }
}
