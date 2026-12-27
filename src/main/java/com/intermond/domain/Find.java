package com.intermond.domain;

import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.Objects;

/** What the agents think of one offer for one of our trucks or loads. */
@Entity
@Table(name = "finds")
public class Find {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Offer offer;

    @ManyToOne(fetch = FetchType.LAZY)
    private Truck truck;

    @ManyToOne(fetch = FetchType.LAZY)
    private Load load;

    /** The state when it was judged; the find is out of date when the state changes. */
    private int seen;

    private boolean interesting;

    private String reason;

    @Embedded
    private PriceSuggestion suggestion;

    private String priceNote;

    private LocalDate pricedOn;

    protected Find() {
    }

    public Find(Offer offer, Truck truck, Load load) {
        this.offer = offer;
        this.truck = truck;
        this.load = load;
    }

    /** Hash of the offer and of our truck or load, so a change of either one counts as new. */
    static int state(Offer offer, Truck truck, Load load) {
        String ours = truck != null ? truck.getDetails().toString() : load.getDetails().toString();
        return Objects.hash(offer.getDetails().toString(), ours);
    }

    public void judge(boolean interesting, String reason) {
        this.interesting = interesting;
        this.reason = reason;
        this.seen = state(offer, truck, load);
        this.suggestion = null;
        this.priceNote = null;
        this.pricedOn = null;
    }

    public boolean isCurrent() {
        return seen == state(offer, truck, load);
    }

    public void price(PriceSuggestion suggestion, String note, LocalDate on) {
        this.suggestion = suggestion;
        this.priceNote = note;
        this.pricedOn = on;
    }

    public Integer getId() {
        return id;
    }

    public Offer getOffer() {
        return offer;
    }

    public Truck getTruck() {
        return truck;
    }

    public Load getLoad() {
        return load;
    }

    public int getSeen() {
        return seen;
    }

    public boolean isInteresting() {
        return interesting;
    }

    public String getReason() {
        return reason;
    }

    public PriceSuggestion getSuggestion() {
        return suggestion;
    }

    public String getPriceNote() {
        return priceNote;
    }

    public LocalDate getPricedOn() {
        return pricedOn;
    }
}
