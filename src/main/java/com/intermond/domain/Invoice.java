package com.intermond.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** An invoice confirmed by the user. The source email is optional (manual entries have none). */
@Entity
@Table(name = "invoices")
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY)
    private Email email;

    private BigDecimal amount;

    protected Invoice() {
    }

    public Invoice(Company company, Email email, BigDecimal amount) {
        this.company = company;
        this.email = email;
        this.amount = amount;
    }

    public Integer getId() {
        return id;
    }

    public Company getCompany() {
        return company;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}
