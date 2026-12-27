package com.intermond.service;

import com.intermond.domain.Distances;
import com.intermond.domain.Find;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.Offer;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.OfferVerdict;
import com.intermond.domain.TruckDetails;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import com.intermond.repository.FindRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Lets the AI judge each new offer for our free trucks and open loads, then prices the interesting ones. */
@Service
public class OfferScout {

    private static final int JUDGED_PER_MATCH = 10;

    private static final Logger log = LoggerFactory.getLogger(OfferScout.class);

    private final MatchService matches;
    private final FindRepository finds;
    private final AiAnalyzer analyzer;
    private final AiBudget budget;
    private final PriceAgent prices;

    public OfferScout(MatchService matches, FindRepository finds, AiAnalyzer analyzer, AiBudget budget,
            PriceAgent prices) {
        this.matches = matches;
        this.finds = finds;
        this.analyzer = analyzer;
        this.budget = budget;
        this.prices = prices;
    }

    @Scheduled(initialDelay = 1, fixedDelay = 15, timeUnit = TimeUnit.MINUTES)
    public synchronized void run() {
        matches.refresh();
        judgeNew();
        prices.run();
    }

    @Async
    public void start() {
        run();
    }

    /** Each offer is judged once, and again only if it or our truck or load changed. Stops when the budget is used. */
    private void judgeNew() {
        LocalDate today = LocalDate.now();
        for (MatchService.Match match : matches.candidates()) {
            List<Offer> batch = match.offers().stream().filter(o -> !match.finds().containsKey(o.getId()))
                    .limit(JUDGED_PER_MATCH).toList();
            if (batch.isEmpty()) {
                continue;
            }
            if (!budget.take()) {
                log.info("The daily AI budget is used up; the offers wait for tomorrow.");
                return;
            }
            List<String> lines = batch.stream().map(o -> offerLine(o.getDetails(), match)).toList();
            try {
                for (OfferVerdict verdict : analyzer.judgeOffers(ours(match), lines, today)) {
                    if (verdict.index() < 0 || verdict.index() >= batch.size()) {
                        continue;
                    }
                    Offer offer = batch.get(verdict.index());
                    Find find = existing(match, offer)
                            .orElseGet(() -> new Find(offer, match.truck(), match.load()));
                    find.judge(verdict.interesting(), verdict.reason());
                    finds.save(find);
                }
            } catch (AiException e) {
                log.warn("Judging the offers failed: {}", e.getMessage());
                return;
            }
        }
    }

    private Optional<Find> existing(MatchService.Match match, Offer offer) {
        return match.truck() != null
                ? finds.findByOfferIdAndTruckId(offer.getId(), match.truck().getId())
                : finds.findByOfferIdAndLoadId(offer.getId(), match.load().getId());
    }

    /** For example "TRUCK: Sofia, BG; free from 2026-12-29; 24000 kg; Volvo FH". Unknown values are left out. */
    private static String ours(MatchService.Match match) {
        List<String> parts = new ArrayList<>();
        if (match.truck() != null) {
            TruckDetails t = match.truck().getDetails();
            parts.add(t.location());
            if (t.freeFrom() != null) {
                parts.add("free from " + t.freeFrom());
            }
            if (t.capacityKg() != null) {
                parts.add(plain(t.capacityKg()) + " kg");
            }
            if (t.type() != null && !t.type().isBlank()) {
                parts.add(t.type());
            }
            return "TRUCK: " + String.join("; ", parts);
        }
        LoadDetails l = match.load().getDetails();
        parts.add(route(l.origin(), l.destination()));
        if (l.pickupOn() != null) {
            parts.add("pickup " + l.pickupOn());
        }
        if (l.weightKg() != null) {
            parts.add(plain(l.weightKg()) + " kg");
        }
        return "LOAD: " + String.join("; ", parts);
    }

    /**
     * For example "Sofia, BG -> Berlin, DE; 12000 kg; Tilt; 2026-12-29; 1450 EUR; 1710 km; 0.85 EUR/km; 40 km empty".
     * The km are the lane of the offer, or of our load for a truck offer; the empty run is our truck to the pickup,
     * or the offered truck to our pickup.
     */
    private static String offerLine(OfferDetails d, MatchService.Match match) {
        List<String> parts = new ArrayList<>();
        parts.add(route(d.origin(), d.destination()));
        if (d.weightKg() != null) {
            parts.add(plain(d.weightKg()) + " kg");
        }
        if (d.bodyType() != null) {
            parts.add(d.bodyType().label());
        }
        if (d.availableOn() != null) {
            parts.add(d.availableOn().toString());
        }
        if (d.price() != null) {
            parts.add(plain(d.price()) + " EUR");
        }
        OptionalInt lane;
        OptionalInt empty;
        if (d.kind() == OfferKind.LOAD) {
            lane = Distances.km(d.origin(), d.destination());
            empty = Distances.km(match.truck().getDetails().location(), d.origin());
        } else {
            LoadDetails l = match.load().getDetails();
            lane = Distances.km(l.origin(), l.destination());
            empty = Distances.km(d.origin(), l.origin());
        }
        if (lane.isPresent()) {
            parts.add(lane.getAsInt() + " km");
            if (d.price() != null && lane.getAsInt() > 0) {
                BigDecimal perKm = d.price().divide(BigDecimal.valueOf(lane.getAsInt()), 2, RoundingMode.HALF_UP);
                parts.add(plain(perKm) + " EUR/km");
            }
        }
        if (empty.isPresent()) {
            parts.add(empty.getAsInt() + " km empty");
        }
        return String.join("; ", parts);
    }

    private static String route(String origin, String destination) {
        return destination == null ? origin : origin + " -> " + destination;
    }

    private static String plain(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }
}
