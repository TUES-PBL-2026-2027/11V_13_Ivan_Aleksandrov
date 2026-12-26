package com.intermond.service;

import com.intermond.domain.BoardOffer;
import com.intermond.domain.BoardSearch;
import com.intermond.domain.Load;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.Offer;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.Truck;
import com.intermond.domain.TruckDetails;
import com.intermond.port.LoadBoard;
import com.intermond.repository.LoadRepository;
import com.intermond.repository.OfferRepository;
import com.intermond.repository.TruckRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Pairs our free trucks with the loads on the boards, and our open loads with the trucks on the boards. */
@Service
public class MatchService {

    /** One free truck (or one open load) with the best offers for it. Exactly one of truck and load is set. */
    public record Match(Truck truck, Load load, List<Offer> offers) {
    }

    private static final int OFFERS_PER_MATCH = 3;

    private static final Logger log = LoggerFactory.getLogger(MatchService.class);

    private final List<LoadBoard> boards;
    private final OfferRepository offers;
    private final LoadRepository loads;
    private final TruckRepository trucks;

    public MatchService(List<LoadBoard> boards, OfferRepository offers, LoadRepository loads, TruckRepository trucks) {
        this.boards = boards;
        this.offers = offers;
        this.loads = loads;
        this.trucks = trucks;
    }

    public List<Match> matches() {
        LocalDate today = LocalDate.now();
        List<Offer> available = offers.findAvailable(today);
        List<Match> result = new ArrayList<>();
        for (Truck truck : trucks.findFree()) {
            List<Offer> fitting = available.stream()
                    .filter(o -> o.getDetails().kind() == OfferKind.LOAD
                            && fitsTruck(o.getDetails(), truck.getDetails()))
                    .sorted(best(truck.getDetails().location(), OfferKind.LOAD)).limit(OFFERS_PER_MATCH).toList();
            result.add(new Match(truck, null, fitting));
        }
        for (Load load : loads.findOpen()) {
            List<Offer> fitting = available.stream()
                    .filter(o -> o.getDetails().kind() == OfferKind.TRUCK
                            && fitsLoad(o.getDetails(), load.getDetails()))
                    .sorted(best(load.getDetails().origin(), OfferKind.TRUCK)).limit(OFFERS_PER_MATCH).toList();
            result.add(new Match(null, load, fitting));
        }
        return result;
    }

    /** Every search is one board and one free truck or open load. A failing board is logged and skipped. */
    @Scheduled(initialDelay = 1, fixedDelay = 30, timeUnit = TimeUnit.MINUTES)
    public synchronized void refresh() {
        LocalDate today = LocalDate.now();
        for (Truck truck : trucks.findFree()) {
            TruckDetails d = truck.getDetails();
            BoardSearch search = new BoardSearch(OfferKind.LOAD, d.location(), null, later(today, d.freeFrom()),
                    d.capacityKg());
            searchAll(search);
        }
        for (Load load : loads.findOpen()) {
            LoadDetails d = load.getDetails();
            BoardSearch search = new BoardSearch(OfferKind.TRUCK, d.origin(), d.destination(),
                    later(today, d.pickupOn()), d.weightKg());
            searchAll(search);
        }
    }

    /** Adds an offer an employee pasted. True if it is now among the best offers. */
    @Transactional
    public boolean addPasted(OfferDetails details) {
        if (details.kind() == OfferKind.LOAD && (details.destination() == null || details.destination().isBlank())) {
            throw new RefusedException("A load needs a destination.");
        }
        Offer offer = offers.save(new Offer(new BoardOffer(UUID.randomUUID().toString(), details)));
        return matches().stream().flatMap(m -> m.offers().stream())
                .anyMatch(o -> Objects.equals(o.getId(), offer.getId()));
    }

    @Transactional
    public void dismiss(int offerId) {
        Offer offer = offers.findById(offerId).orElseThrow(NotFoundException::new);
        offer.dismiss();
        offers.save(offer);
    }

    private void searchAll(BoardSearch search) {
        for (LoadBoard board : boards) {
            try {
                for (BoardOffer found : board.search(search)) {
                    Optional<Offer> existing = offers.findByDetailsBoardAndExternalId(
                            found.details().board(), found.externalId());
                    if (existing.isPresent()) {
                        existing.get().refresh(found.details());
                        offers.save(existing.get());
                    } else {
                        offers.save(new Offer(found));
                    }
                }
            } catch (RuntimeException e) {
                log.warn("Board search failed: {}", e.getMessage());
            }
        }
    }

    private static LocalDate later(LocalDate today, LocalDate date) {
        return date != null && date.isAfter(today) ? date : today;
    }

    /** A load offer for a truck: not heavier than the capacity, not before the truck is free, same country. */
    static boolean fitsTruck(OfferDetails offer, TruckDetails truck) {
        return atMost(offer.weightKg(), truck.capacityKg())
                && (offer.availableOn() == null || truck.freeFrom() == null
                        || !offer.availableOn().isBefore(truck.freeFrom()))
                && sameCountry(offer.origin(), truck.location());
    }

    /** A truck offer for a load: enough capacity, there by the pickup date, same origin and destination country. */
    static boolean fitsLoad(OfferDetails offer, LoadDetails load) {
        return atMost(load.weightKg(), offer.weightKg())
                && (offer.availableOn() == null || load.pickupOn() == null
                        || !offer.availableOn().isAfter(load.pickupOn()))
                && sameCountry(offer.origin(), load.origin())
                && sameCountry(offer.destination(), load.destination());
    }

    /** Null, meaning unknown, fits. */
    private static boolean atMost(BigDecimal weight, BigDecimal limit) {
        return weight == null || limit == null || weight.compareTo(limit) <= 0;
    }

    /** Places are written "Town, CC". Blank or unknown places fit. */
    private static boolean sameCountry(String a, String b) {
        String x = country(a);
        String y = country(b);
        return x == null || y == null || x.equals(y);
    }

    static String country(String place) {
        if (place == null || place.isBlank() || !place.contains(",")) {
            return null;
        }
        String code = place.substring(place.lastIndexOf(',') + 1).strip();
        return code.length() == 2 ? code.toUpperCase() : null;
    }

    private static String town(String place) {
        return place == null ? "" : place.split(",")[0].strip().toLowerCase();
    }

    /** Same town first, then the best price for us (nulls last), then id. */
    private static Comparator<Offer> best(String place, OfferKind kind) {
        Comparator<Offer> sameTown = Comparator.comparing(
                (Offer o) -> !town(o.getDetails().origin()).equals(town(place)));
        Comparator<BigDecimal> price = kind == OfferKind.LOAD
                ? Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder())
                : Comparator.nullsLast(Comparator.<BigDecimal>naturalOrder());
        return sameTown.thenComparing(Comparator.comparing((Offer o) -> o.getDetails().price(), price))
                .thenComparing(Offer::getId);
    }
}
