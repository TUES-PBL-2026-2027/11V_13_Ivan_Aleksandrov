package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.domain.Board;
import com.intermond.domain.BoardOffer;
import com.intermond.domain.BoardSearch;
import com.intermond.domain.Deal;
import com.intermond.domain.Find;
import com.intermond.domain.Load;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.LoadStatus;
import com.intermond.domain.Offer;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.PriceSuggestion;
import com.intermond.domain.Truck;
import com.intermond.domain.TruckDetails;
import com.intermond.domain.TruckStatus;
import com.intermond.domain.User;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import com.intermond.repository.FindRepository;
import com.intermond.service.PriceAgent.Advice;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PriceAgentTest {

    private static final LocalDate TODAY = LocalDate.now();
    private static final PriceSuggestion SUGGESTION = new PriceSuggestion(new BigDecimal("1480"),
            new BigDecimal("1350"), new BigDecimal("1600"), 6);

    private final MatchService matches = mock(MatchService.class);
    private final PriceAdvisor advisor = mock(PriceAdvisor.class);
    private final FindRepository finds = mock(FindRepository.class);
    private final AiAnalyzer analyzer = mock(AiAnalyzer.class);
    private final AiBudget budget = mock(AiBudget.class);
    private final PriceAgent agent = new PriceAgent(matches, advisor, finds, analyzer, budget);

    @BeforeEach
    void budgetAllowsAndSavesGoThrough() {
        when(budget.take()).thenReturn(true);
        when(finds.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void run_pricesAnInterestingCurrentFind_explainsIt_andSavesItWithTodaysDate() {
        Find find = find(1, 2, "Sofia, BG", "Berlin, DE");
        when(finds.findCurrent(any())).thenReturn(List.of(find));
        when(advisor.suggest(find.getOffer(), null)).thenReturn(Optional.of(SUGGESTION));
        when(analyzer.explainPrice(anyString())).thenReturn("It is the middle of similar offers.");

        agent.run();

        assertThat(find.getSuggestion()).isEqualTo(SUGGESTION);
        assertThat(find.getPriceNote()).isEqualTo("It is the middle of similar offers.");
        assertThat(find.getPricedOn()).isEqualTo(TODAY);
        verify(matches).search(new BoardSearch(OfferKind.LOAD, "Sofia, BG", "Berlin, DE", TODAY, null));
        verify(finds).save(find);
    }

    @Test
    void run_skipsFindsThatAreNotInterestingNotCurrentOrPricedToday() {
        Find notGood = find(1, 2, "Sofia, BG", "Berlin, DE");
        notGood.judge(false, "Too cheap.");
        Find pricedToday = find(3, 2, "Sofia, BG", "Berlin, DE");
        pricedToday.price(SUGGESTION, "Done.", TODAY);
        Find outdated = find(4, 2, "Sofia, BG", "Berlin, DE");
        outdated.getOffer().refresh(new OfferDetails(Board.OTHER, OfferKind.LOAD, "Acme", "Sofia, BG", "Berlin, DE",
                null, null, new BigDecimal("950"), null, null, null, null));
        when(finds.findCurrent(any())).thenReturn(List.of(notGood, pricedToday, outdated));

        agent.run();

        verify(matches, never()).search(any());
        verify(advisor, never()).suggest(any(), any());
    }

    @Test
    void run_searchesEachLaneOnlyOnce() {
        when(finds.findCurrent(any())).thenReturn(List.of(
                find(1, 2, "Sofia, BG", "Berlin, DE"), find(3, 4, "Sofia, BG", "Berlin, DE")));

        agent.run();

        verify(matches, times(1)).search(any());
        verify(advisor, times(2)).suggest(any(), any());
    }

    @Test
    void withoutBudget_theSuggestionIsKept_butNoNoteIsWritten() {
        when(budget.take()).thenReturn(false);
        Find find = find(1, 2, "Sofia, BG", "Berlin, DE");
        when(finds.findCurrent(any())).thenReturn(List.of(find));
        when(advisor.suggest(any(), any())).thenReturn(Optional.of(SUGGESTION));

        agent.run();

        verify(analyzer, never()).explainPrice(any());
        assertThat(find.getSuggestion()).isEqualTo(SUGGESTION);
        assertThat(find.getPriceNote()).isNull();
    }

    @Test
    void aiFailure_leavesTheNoteEmpty() {
        Find find = find(1, 2, "Sofia, BG", "Berlin, DE");
        when(finds.findCurrent(any())).thenReturn(List.of(find));
        when(advisor.suggest(any(), any())).thenReturn(Optional.of(SUGGESTION));
        when(analyzer.explainPrice(any())).thenThrow(new AiException("Claude is down"));

        agent.run();

        assertThat(find.getSuggestion()).isEqualTo(SUGGESTION);
        assertThat(find.getPriceNote()).isNull();
    }

    @Test
    void unchangedSuggestion_keepsTheNote() {
        Find find = find(1, 2, "Sofia, BG", "Berlin, DE");
        find.price(SUGGESTION, "Old note.", TODAY.minusDays(1));
        when(finds.findCurrent(any())).thenReturn(List.of(find));
        when(advisor.suggest(any(), any())).thenReturn(Optional.of(SUGGESTION));

        agent.run();

        verify(analyzer, never()).explainPrice(any());
        assertThat(find.getPriceNote()).isEqualTo("Old note.");
        assertThat(find.getPricedOn()).isEqualTo(TODAY);
    }

    @Test
    void forDeal_loadOffer_usesTheFindOfTheTruck() {
        Find find = find(1, 2, "Sofia, BG", "Berlin, DE");
        find.price(SUGGESTION, "Note.", TODAY);
        when(finds.findByOfferIdAndTruckId(1, 2)).thenReturn(Optional.of(find));

        assertThat(agent.forDeal(deal(find.getOffer(), null, find.getTruck())))
                .hasValue(new Advice(SUGGESTION, "Note."));
    }

    @Test
    void forDeal_truckOffer_usesTheFindOfTheLoad() {
        Offer offer = offer(1, OfferKind.TRUCK);
        Load load = load(5);
        Find find = new Find(offer, null, load);
        find.judge(true, "Good.");
        find.price(SUGGESTION, "Note.", TODAY);
        when(finds.findByOfferIdAndLoadId(1, 5)).thenReturn(Optional.of(find));

        assertThat(agent.forDeal(deal(offer, load, null))).hasValue(new Advice(SUGGESTION, "Note."));
    }

    @Test
    void forDeal_withoutFind_asksTheAdvisor_andHasNoNote() {
        Offer loadOffer = offer(1, OfferKind.LOAD);
        when(advisor.suggest(loadOffer, null)).thenReturn(Optional.of(SUGGESTION));
        assertThat(agent.forDeal(deal(loadOffer, null, truck(2)))).hasValue(new Advice(SUGGESTION, null));

        Offer truckOffer = offer(3, OfferKind.TRUCK);
        Load load = load(5);
        when(advisor.suggest(truckOffer, load)).thenReturn(Optional.of(SUGGESTION));
        assertThat(agent.forDeal(deal(truckOffer, load, null))).hasValue(new Advice(SUGGESTION, null));
    }

    @Test
    void forDeal_droppedDeal_hasNoAdvice() {
        Offer offer = offer(1, OfferKind.LOAD);
        Deal deal = deal(offer, null, truck(2));
        deal.drop();

        assertThat(agent.forDeal(deal)).isEmpty();
        verify(finds, never()).findByOfferIdAndTruckId(any(), any());
    }

    private static Find find(int offerId, int truckId, String origin, String destination) {
        Offer offer = new Offer(new BoardOffer("ext-" + offerId, new OfferDetails(Board.OTHER, OfferKind.LOAD, "Acme",
                origin, destination, null, null, new BigDecimal("900"), null, null, null, null)));
        ReflectionTestUtils.setField(offer, "id", offerId);
        Find find = new Find(offer, truck(truckId), null);
        find.judge(true, "Good.");
        return find;
    }

    private static Offer offer(int id, OfferKind kind) {
        Offer offer = new Offer(new BoardOffer("ext-" + id, new OfferDetails(Board.OTHER, kind, "Acme", "Sofia, BG",
                "Berlin, DE", null, null, new BigDecimal("900"), null, null, null, null)));
        ReflectionTestUtils.setField(offer, "id", id);
        return offer;
    }

    private static Truck truck(int id) {
        Truck truck = new Truck(new TruckDetails("CB1234AB", "Van", "Sofia, BG", null, null, TruckStatus.FREE, null),
                "test");
        ReflectionTestUtils.setField(truck, "id", id);
        return truck;
    }

    private static Load load(int id) {
        Load load = new Load(new LoadDetails("Acme", true, "Sofia, BG", "Berlin, DE", null, null, LoadStatus.OPEN,
                null), "test");
        ReflectionTestUtils.setField(load, "id", id);
        return load;
    }

    private static Deal deal(Offer offer, Load load, Truck truck) {
        return new Deal(offer, load, truck, new User("oid-ivan", "Ivan"), "Subject", "Draft");
    }
}
