package com.intermond.service;

import com.intermond.domain.BodyType;
import com.intermond.domain.Distances;
import com.intermond.domain.Load;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.Offer;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.PriceSuggestion;
import com.intermond.domain.TruckShare;
import com.intermond.repository.OfferRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Suggests a price from the similar offers on the boards: the median price per km, for our lane and part. */
@Service
public class PriceAdvisor {

    static final int MIN_SIMILAR = 3;
    private static final int TOWN_RANGE_KM = 150;
    private static final int DATE_RANGE_DAYS = 30;

    /** The lane, weight and date that a price is for. Date is today when unknown. */
    record Lane(String origin, String destination, BigDecimal weightKg, LocalDate date) {
    }

    private final OfferRepository offers;

    public PriceAdvisor(OfferRepository offers) {
        this.offers = offers;
    }

    /** Our load is given for a truck offer, else null. Empty if there are too few similar offers or the lane is unknown. */
    public Optional<PriceSuggestion> suggest(Offer offer, Load load) {
        OfferDetails mine = offer.getDetails();
        Lane lane = lane(offer, load);
        int ourKm = Distances.km(lane.origin(), lane.destination()).orElse(0);
        if (ourKm <= 0) {
            return Optional.empty();
        }
        LocalDate until = lane.date().plusDays(DATE_RANGE_DAYS);
        List<Offer> priced = offers.findPriced(mine.kind(), lane.date().minusDays(DATE_RANGE_DAYS)).stream()
                .filter(c -> !Objects.equals(c.getId(), offer.getId()))
                .filter(c -> c.getDetails().availableOn() == null || !c.getDetails().availableOn().isAfter(until))
                .filter(c -> bodyFits(mine.bodyType(), c.getDetails().bodyType()))
                .toList();
        List<Double> rates = rates(priced, lane, false);
        if (rates.size() < MIN_SIMILAR) {
            rates = rates(priced, lane, true);
        }
        if (rates.size() < MIN_SIMILAR) {
            return Optional.empty();
        }
        Collections.sort(rates);
        double ourPart = part(mine.kind(), lane.weightKg());
        double scale = ourKm * ourPart;
        return Optional.of(new PriceSuggestion(money(quantile(rates, 0.5) * scale),
                money(quantile(rates, 0.25) * scale), money(quantile(rates, 0.75) * scale), rates.size()));
    }

    static Lane lane(Offer offer, Load load) {
        LocalDate today = LocalDate.now();
        if (load != null) {
            LoadDetails d = load.getDetails();
            return new Lane(d.origin(), d.destination(), d.weightKg(), d.pickupOn() != null ? d.pickupOn() : today);
        }
        OfferDetails d = offer.getDetails();
        return new Lane(d.origin(), d.destination(), d.weightKg(), d.availableOn() != null ? d.availableOn() : today);
    }

    /** A load fills a part of a truck and pays more than its share; a truck offer is priced as a whole truck. */
    static double part(OfferKind kind, BigDecimal weightKg) {
        return kind == OfferKind.LOAD ? TruckShare.of(weightKg) : 1;
    }

    /** Price per km of a full truck for each similar offer. Offers without a known distance are skipped. */
    private static List<Double> rates(List<Offer> priced, Lane lane, boolean sameCountries) {
        List<Double> rates = new ArrayList<>();
        for (Offer c : priced) {
            OfferDetails d = c.getDetails();
            boolean similar = sameCountries ? sameCountries(lane, d) : near(lane, d);
            int km = Distances.km(d.origin(), d.destination()).orElse(0);
            if (similar && km > 0) {
                rates.add(d.price().doubleValue() / km / part(d.kind(), d.weightKg()));
            }
        }
        return rates;
    }

    private static boolean near(Lane lane, OfferDetails d) {
        return within(lane.origin(), d.origin()) && within(lane.destination(), d.destination());
    }

    private static boolean within(String a, String b) {
        return Distances.km(a, b).orElse(Integer.MAX_VALUE) <= TOWN_RANGE_KM;
    }

    private static boolean sameCountries(Lane lane, OfferDetails d) {
        return Objects.equals(MatchService.country(lane.origin()), MatchService.country(d.origin()))
                && Objects.equals(MatchService.country(lane.destination()), MatchService.country(d.destination()));
    }

    /** Unknown body types fit. */
    private static boolean bodyFits(BodyType mine, BodyType theirs) {
        return mine == null || theirs == null || mine == theirs;
    }

    /** Linear between the two nearest values of the sorted list. */
    static double quantile(List<Double> sorted, double p) {
        double position = (sorted.size() - 1) * p;
        int low = (int) Math.floor(position);
        int high = (int) Math.ceil(position);
        return sorted.get(low) + (sorted.get(high) - sorted.get(low)) * (position - low);
    }

    /** Rounded to 10 EUR, at least 10. */
    private static BigDecimal money(double value) {
        long tens = Math.max(1, Math.round(value / 10));
        return BigDecimal.valueOf(tens * 10).setScale(2, RoundingMode.HALF_UP);
    }
}
