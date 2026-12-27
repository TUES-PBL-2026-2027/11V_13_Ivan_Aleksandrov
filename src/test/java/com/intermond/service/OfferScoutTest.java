package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.domain.Board;
import com.intermond.domain.BoardOffer;
import com.intermond.domain.Find;
import com.intermond.domain.Load;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.LoadStatus;
import com.intermond.domain.Offer;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.OfferVerdict;
import com.intermond.domain.Truck;
import com.intermond.domain.TruckDetails;
import com.intermond.domain.TruckStatus;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import com.intermond.repository.FindRepository;
import com.intermond.service.MatchService.Match;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class OfferScoutTest {

    private final MatchService matches = mock(MatchService.class);
    private final FindRepository finds = mock(FindRepository.class);
    private final AiAnalyzer analyzer = mock(AiAnalyzer.class);
    private final AiBudget budget = mock(AiBudget.class);
    private final PriceAgent prices = mock(PriceAgent.class);
    private final OfferScout scout = new OfferScout(matches, finds, analyzer, budget, prices);
    private final Truck truck = truck();

    @BeforeEach
    void budgetAllowsAndSavesGoThrough() {
        when(budget.take()).thenReturn(true);
        when(finds.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void newOffer_isJudgedOnce_theVerdictIsSaved_andThePricesRun() {
        when(matches.candidates()).thenReturn(List.of(new Match(truck, null, List.of(offer(1)), Map.of())));
        when(analyzer.judgeOffers(anyString(), any(), any())).thenReturn(List.of(new OfferVerdict(0, true, "Good.")));

        scout.run();

        verify(matches).refresh();
        ArgumentCaptor<Find> saved = ArgumentCaptor.forClass(Find.class);
        verify(finds).save(saved.capture());
        assertThat(saved.getValue().isInteresting()).isTrue();
        assertThat(saved.getValue().getReason()).isEqualTo("Good.");
        verify(prices).run();
    }

    @Test
    void offerWithACurrentFind_isNotJudgedAgain() {
        Offer offer = offer(1);
        Find find = new Find(offer, truck, null);
        find.judge(true, "Good.");
        when(matches.candidates()).thenReturn(List.of(new Match(truck, null, List.of(offer), Map.of(1, find))));

        scout.run();

        verify(analyzer, never()).judgeOffers(any(), any(), any());
    }

    @Test
    void changedOffer_isJudgedAgain_andTheOldFindIsUpdated() {
        Offer offer = offer(1);
        Find old = new Find(offer, truck, null);
        old.judge(false, "Old.");
        when(finds.findByOfferIdAndTruckId(1, 2)).thenReturn(Optional.of(old));
        when(matches.candidates()).thenReturn(List.of(new Match(truck, null, List.of(offer), Map.of())));
        when(analyzer.judgeOffers(anyString(), any(), any())).thenReturn(List.of(new OfferVerdict(0, true, "Now good.")));

        scout.run();

        ArgumentCaptor<Find> saved = ArgumentCaptor.forClass(Find.class);
        verify(finds).save(saved.capture());
        assertThat(saved.getValue()).isSameAs(old);
        assertThat(old.isInteresting()).isTrue();
    }

    @Test
    void noBudgetLeft_nothingIsJudged_butThePricesStillRun() {
        when(budget.take()).thenReturn(false);
        when(matches.candidates()).thenReturn(List.of(new Match(truck, null, List.of(offer(1)), Map.of())));

        scout.run();

        verify(analyzer, never()).judgeOffers(any(), any(), any());
        verify(prices).run();
    }

    @Test
    void aiFailure_endsTheJudging_notTheRun() {
        Load load = load(5);
        when(matches.candidates()).thenReturn(List.of(
                new Match(truck, null, List.of(offer(1)), Map.of()),
                new Match(null, load, List.of(offer(3)), Map.of())));
        when(analyzer.judgeOffers(anyString(), any(), any())).thenThrow(new AiException("Claude is down"));

        scout.run();

        verify(analyzer, times(1)).judgeOffers(anyString(), any(), any());
        verify(prices).run();
    }

    @Test
    void atMostTenOffersPerMatchAreJudgedInOneCall() {
        List<Offer> many = IntStream.rangeClosed(1, 12).mapToObj(OfferScoutTest::offer).toList();
        when(matches.candidates()).thenReturn(List.of(new Match(truck, null, many, Map.of())));
        when(analyzer.judgeOffers(anyString(), any(), any())).thenReturn(List.of());

        scout.run();

        verify(analyzer).judgeOffers(anyString(), argThat((List<String> lines) -> lines.size() == 10), any());
    }

    private static Offer offer(int id) {
        Offer offer = new Offer(new BoardOffer("ext-" + id, new OfferDetails(Board.OTHER, OfferKind.LOAD, "Acme",
                "Sofia, BG", "Berlin, DE", null, null, new BigDecimal("900"), null, null, null, null)));
        ReflectionTestUtils.setField(offer, "id", id);
        return offer;
    }

    private static Truck truck() {
        Truck truck = new Truck(new TruckDetails("CB1234AB", "Van", "Sofia, BG", null, null, TruckStatus.FREE, null),
                "test");
        ReflectionTestUtils.setField(truck, "id", 2);
        return truck;
    }

    private static Load load(int id) {
        Load load = new Load(new LoadDetails("Acme", true, "Sofia, BG", "Berlin, DE", null, null, LoadStatus.OPEN,
                null), "test");
        ReflectionTestUtils.setField(load, "id", id);
        return load;
    }
}
