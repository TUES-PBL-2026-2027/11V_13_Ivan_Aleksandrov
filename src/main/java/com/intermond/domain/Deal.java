package com.intermond.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** A deal made from an offer: the load and truck it joins, the prices, and the email to the other side. */
@Entity
@Table(name = "deals")
public class Deal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Offer offer;

    @ManyToOne(fetch = FetchType.LAZY)
    private Load load;

    @ManyToOne(fetch = FetchType.LAZY)
    private Truck truck;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;

    private BigDecimal targetPrice;

    private BigDecimal agreedPrice;

    private boolean approved;

    private DealStatus status = DealStatus.OPEN;

    private String subject;

    private String draft;

    private String sentText;

    private OffsetDateTime sentAt;

    private OffsetDateTime createdAt;

    @Version
    private int version;

    protected Deal() {
    }

    public Deal(Offer offer, Load load, Truck truck, User user, String subject, String draft) {
        this.offer = offer;
        this.load = load;
        this.truck = truck;
        this.user = user;
        this.subject = subject;
        this.draft = draft;
        this.targetPrice = load == null ? null : load.getTargetPrice();
        this.createdAt = OffsetDateTime.now();
    }

    public void setLoad(Load load) {
        this.load = load;
    }

    /** Exactly the price a client-admin approved, or close enough to the target. */
    public boolean allows(BigDecimal price, int tolerancePercent) {
        if (approved && agreedPrice != null && price.compareTo(agreedPrice) == 0) {
            return true;
        }
        if (targetPrice == null) {
            return false;
        }
        BigDecimal hundred = BigDecimal.valueOf(100);
        BigDecimal tolerance = BigDecimal.valueOf(tolerancePercent);
        if (offer.getDetails().kind() == OfferKind.TRUCK) {
            BigDecimal limit = targetPrice.multiply(hundred.add(tolerance)).divide(hundred);
            return price.compareTo(limit) <= 0;
        }
        BigDecimal limit = targetPrice.multiply(hundred.subtract(tolerance)).divide(hundred);
        return price.compareTo(limit) >= 0;
    }

    public void agreeOn(BigDecimal price, int tolerancePercent) {
        this.agreedPrice = price;
        this.approved = false;
        this.status = allows(price, tolerancePercent) ? DealStatus.AGREED : DealStatus.PRICE_CHECK;
    }

    public void setTarget(BigDecimal target, int tolerancePercent) {
        this.targetPrice = target;
        if (status == DealStatus.PRICE_CHECK && agreedPrice != null) {
            status = allows(agreedPrice, tolerancePercent) ? DealStatus.AGREED : DealStatus.PRICE_CHECK;
        }
    }

    public void approve() {
        this.approved = true;
        this.status = DealStatus.AGREED;
    }

    public void reject() {
        this.agreedPrice = null;
        this.status = DealStatus.OPEN;
    }

    public void drop() {
        this.status = DealStatus.DROPPED;
    }

    public void sent(String text) {
        this.draft = text;
        this.sentText = text;
        this.sentAt = OffsetDateTime.now();
    }

    public Integer getId() {
        return id;
    }

    public int getVersion() {
        return version;
    }

    public Offer getOffer() {
        return offer;
    }

    public Load getLoad() {
        return load;
    }

    public Truck getTruck() {
        return truck;
    }

    public User getUser() {
        return user;
    }

    public BigDecimal getTargetPrice() {
        return targetPrice;
    }

    public BigDecimal getAgreedPrice() {
        return agreedPrice;
    }

    public boolean isApproved() {
        return approved;
    }

    public DealStatus getStatus() {
        return status;
    }

    public String getSubject() {
        return subject;
    }

    public String getDraft() {
        return draft;
    }

    public String getSentText() {
        return sentText;
    }

    public OffsetDateTime getSentAt() {
        return sentAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
