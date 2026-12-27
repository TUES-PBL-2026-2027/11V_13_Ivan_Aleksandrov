package com.intermond.service;

import com.intermond.domain.BoardSearch;
import com.intermond.domain.Deal;
import com.intermond.domain.DealStatus;
import com.intermond.domain.Distances;
import com.intermond.domain.Find;
import com.intermond.domain.Load;
import com.intermond.domain.Offer;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.PriceSuggestion;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import com.intermond.repository.FindRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Prices every interesting offer from similar offers on the boards, and explains the price in a sentence. */
@Service
public class PriceAgent {

    /** The suggested price for a deal, and the AI's explanation of it if there is one. */
    public record Advice(PriceSuggestion suggestion, String note) {
    }

    private static final Logger log = LoggerFactory.getLogger(PriceAgent.class);

    private final MatchService matches;
    private final PriceAdvisor advisor;
    private final FindRepository finds;
    private final AiAnalyzer analyzer;
    private final AiBudget budget;

    public PriceAgent(MatchService matches, PriceAdvisor advisor, FindRepository finds, AiAnalyzer analyzer,
            AiBudget budget) {
        this.matches = matches;
        this.advisor = advisor;
        this.finds = finds;
        this.analyzer = analyzer;
        this.budget = budget;
    }

    /** Each lane is searched once per run, so the agents do not feed each other new samples without end. */
    public void run() {
        LocalDate today = LocalDate.now();
        Set<String> searched = new HashSet<>();
        for (Find find : finds.findCurrent(today)) {
            if (!find.isInteresting() || !find.isCurrent() || today.equals(find.getPricedOn())) {
                continue;
            }
            Offer offer = find.getOffer();
            Load load = find.getLoad();
            PriceAdvisor.Lane lane = PriceAdvisor.lane(offer, load);
            OfferKind kind = offer.getDetails().kind();
            if (lane.destination() != null && searched.add(kind + "|" + lane.origin() + "|" + lane.destination())) {
                matches.search(new BoardSearch(kind, lane.origin(), lane.destination(), today, null));
            }
            Optional<PriceSuggestion> suggestion = advisor.suggest(offer, load);
            String note = null;
            if (suggestion.isPresent()) {
                boolean changed = !suggestion.get().equals(find.getSuggestion()) || find.getPriceNote() == null;
                note = changed ? explain(offer, lane, suggestion.get()) : find.getPriceNote();
            }
            find.price(suggestion.orElse(null), note, today);
            finds.save(find);
        }
    }

    /** The suggestion for a deal that is still open. Empty if there is none. */
    public Optional<Advice> forDeal(Deal deal) {
        if (deal.getStatus() != DealStatus.OPEN && deal.getStatus() != DealStatus.PRICE_CHECK) {
            return Optional.empty();
        }
        Offer offer = deal.getOffer();
        Optional<Find> found;
        Load load = null;
        if (offer.getDetails().kind() == OfferKind.LOAD) {
            found = deal.getTruck() == null ? Optional.empty()
                    : finds.findByOfferIdAndTruckId(offer.getId(), deal.getTruck().getId());
        } else {
            load = deal.getLoad();
            found = load == null ? Optional.empty() : finds.findByOfferIdAndLoadId(offer.getId(), load.getId());
        }
        if (found.isPresent() && found.get().isCurrent() && found.get().getSuggestion() != null) {
            return Optional.of(new Advice(found.get().getSuggestion(), found.get().getPriceNote()));
        }
        return advisor.suggest(offer, load).map(s -> new Advice(s, null));
    }

    /** Null if there is no budget or the AI fails: the price is shown without an explanation then. */
    private String explain(Offer offer, PriceAdvisor.Lane lane, PriceSuggestion suggestion) {
        if (!budget.take()) {
            return null;
        }
        try {
            return analyzer.explainPrice(facts(offer, lane, suggestion));
        } catch (AiException e) {
            log.warn("Price explanation failed: {}", e.getMessage());
            return null;
        }
    }

    private static String facts(Offer offer, PriceAdvisor.Lane lane, PriceSuggestion s) {
        OfferDetails d = offer.getDetails();
        int km = Distances.km(lane.origin(), lane.destination()).orElse(0);
        int percent = (int) Math.round(PriceAdvisor.part(d.kind(), lane.weightKg()) * 100);
        return "Lane: " + lane.origin() + " -> " + lane.destination() + ". Distance: " + km + " km. Weight: "
                + plain(lane.weightKg()) + " kg. Part of a 24 t truck: " + percent + "%. Date: " + lane.date()
                + ". Suggested price: " + plain(s.price()) + " EUR (range " + plain(s.priceLow()) + " to "
                + plain(s.priceHigh()) + "), from " + s.similarOffers() + " similar offers. "
                + (d.kind() == OfferKind.TRUCK ? "We pay this price, so lower is better for us."
                        : "We are paid this price, so higher is better for us.")
                + comparison(d, s);
    }

    private static String comparison(OfferDetails offer, PriceSuggestion s) {
        if (offer.price() == null) {
            return " The offer has no price.";
        }
        boolean better = s.targetFor(offer).compareTo(s.price()) != 0;
        return " The other company offers " + plain(offer.price()) + " EUR, which is "
                + (better ? "better" : "not better") + " for us than the suggested price.";
    }

    private static String plain(BigDecimal amount) {
        return amount == null ? "unknown" : amount.stripTrailingZeros().toPlainString();
    }
}
