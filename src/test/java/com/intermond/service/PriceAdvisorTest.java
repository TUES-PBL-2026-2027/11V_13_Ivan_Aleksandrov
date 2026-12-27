package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

import com.intermond.domain.Board;
import com.intermond.domain.BodyType;
import com.intermond.domain.BoardOffer;
import com.intermond.domain.Distances;
import com.intermond.domain.Load;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.LoadStatus;
import com.intermond.domain.Offer;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.TruckShare;
import com.intermond.repository.OfferRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PriceAdvisorTest {

    private static final LocalDate DAY = LocalDate.of(2027, 1, 4);
    private static final String SOFIA = "Sofia, BG";
    private static final String BERLIN = "Berlin, DE";
    private static final double KM = Distances.km(SOFIA, BERLIN).getAsInt();

    private final OfferRepository offers = mock(OfferRepository.class);
    private final PriceAdvisor advisor = new PriceAdvisor(offers);

    @Test
    void median_ofSimilarOffers_scaledToOurLane_andItselfLeftOut() {
        Offer ours = offer(99, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, BodyType.TILT, 1500);
        when(offers.findPriced(OfferKind.LOAD, DAY.minusDays(30))).thenReturn(List.of(
                offer(99, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, BodyType.TILT, 5.0 * KM),
                offer(1, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, BodyType.TILT, 1.0 * KM),
                offer(2, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, BodyType.TILT, 1.2 * KM),
                offer(3, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, BodyType.TILT, 1.4 * KM)));

        var suggestion = advisor.suggest(ours, null).orElseThrow();

        assertThat(suggestion.price().doubleValue()).isCloseTo(1.2 * KM, within(10.0));
        assertThat(suggestion.priceLow()).isLessThanOrEqualTo(suggestion.price());
        assertThat(suggestion.priceHigh()).isGreaterThanOrEqualTo(suggestion.price());
        assertThat(suggestion.similarOffers()).isEqualTo(3);
        verify(offers).findPriced(OfferKind.LOAD, DAY.minusDays(30));
    }

    @Test
    void partLoad_paysItsShareOfAWholeTruck() {
        Offer ours = offer(99, OfferKind.LOAD, SOFIA, BERLIN, DAY, 6000, null, 800);
        when(offers.findPriced(any(), any())).thenReturn(List.of(
                offer(1, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, null, 1.2 * KM),
                offer(2, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, null, 1.2 * KM),
                offer(3, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, null, 1.2 * KM)));

        var suggestion = advisor.suggest(ours, null).orElseThrow();

        assertThat(suggestion.price().doubleValue())
                .isCloseTo(1.2 * KM * TruckShare.of(BigDecimal.valueOf(6000)), within(10.0));
    }

    @Test
    void fewerThanThreeNearby_usesTheSameCountries() {
        Offer ours = offer(99, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, BodyType.TILT, 1500);
        double varnaKm = Distances.km("Varna, BG", "Hamburg, DE").getAsInt();
        when(offers.findPriced(any(), any())).thenReturn(List.of(
                offer(1, OfferKind.LOAD, "Varna, BG", "Hamburg, DE", DAY, 24000, BodyType.TILT, 1.0 * varnaKm),
                offer(2, OfferKind.LOAD, "Varna, BG", "Hamburg, DE", DAY, 24000, BodyType.TILT, 1.2 * varnaKm),
                offer(3, OfferKind.LOAD, "Varna, BG", "Hamburg, DE", DAY, 24000, BodyType.TILT, 1.4 * varnaKm)));

        var suggestion = advisor.suggest(ours, null).orElseThrow();

        assertThat(suggestion.price().doubleValue()).isCloseTo(1.2 * KM, within(10.0));
    }

    @Test
    void tooFewSimilarOffers_noSuggestion() {
        Offer ours = offer(99, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, null, 1500);
        when(offers.findPriced(any(), any())).thenReturn(List.of(
                offer(1, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, null, 1.2 * KM),
                offer(2, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, null, 1.2 * KM)));

        assertThat(advisor.suggest(ours, null)).isEmpty();
    }

    @Test
    void otherBodyType_isNotSimilar_butUnknownIs() {
        Offer ours = offer(99, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, BodyType.TILT, 1500);
        when(offers.findPriced(any(), any())).thenReturn(List.of(
                offer(1, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, BodyType.TILT, 1.2 * KM),
                offer(2, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, BodyType.TILT, 1.2 * KM),
                offer(3, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, BodyType.REFRIGERATED, 3.0 * KM),
                offer(4, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, BodyType.REFRIGERATED, 3.0 * KM),
                offer(5, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, null, 1.2 * KM)));

        var suggestion = advisor.suggest(ours, null).orElseThrow();

        assertThat(suggestion.similarOffers()).isEqualTo(3);
        assertThat(suggestion.price().doubleValue()).isCloseTo(1.2 * KM, within(10.0));
    }

    @Test
    void dateMoreThanThirtyDaysAway_isNotSimilar() {
        Offer ours = offer(99, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, null, 1500);
        when(offers.findPriced(any(), any())).thenReturn(List.of(
                offer(1, OfferKind.LOAD, SOFIA, BERLIN, DAY.plusDays(31), 24000, null, 1.2 * KM),
                offer(2, OfferKind.LOAD, SOFIA, BERLIN, DAY.plusDays(31), 24000, null, 1.2 * KM),
                offer(3, OfferKind.LOAD, SOFIA, BERLIN, DAY.plusDays(31), 24000, null, 1.2 * KM)));
        assertThat(advisor.suggest(ours, null)).isEmpty();

        when(offers.findPriced(any(), any())).thenReturn(List.of(
                offer(1, OfferKind.LOAD, SOFIA, BERLIN, DAY.minusDays(30), 24000, null, 1.2 * KM),
                offer(2, OfferKind.LOAD, SOFIA, BERLIN, DAY.minusDays(30), 24000, null, 1.2 * KM),
                offer(3, OfferKind.LOAD, SOFIA, BERLIN, DAY.minusDays(30), 24000, null, 1.2 * KM)));
        assertThat(advisor.suggest(ours, null)).isPresent();
    }

    @Test
    void unknownTown_isNoSuggestionForOurLane_andSkippedAsACompared() {
        Offer unknownLane = offer(99, OfferKind.LOAD, "Atlantis, XX", BERLIN, DAY, 24000, null, 1500);
        assertThat(advisor.suggest(unknownLane, null)).isEmpty();

        Offer ours = offer(98, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, null, 1500);
        when(offers.findPriced(any(), any())).thenReturn(List.of(
                offer(1, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, null, 1.2 * KM),
                offer(2, OfferKind.LOAD, SOFIA, BERLIN, DAY, 24000, null, 1.2 * KM),
                offer(3, OfferKind.LOAD, "Atlantis, XX", BERLIN, DAY, 24000, null, 1.2 * KM)));
        assertThat(advisor.suggest(ours, null)).isEmpty();
    }

    @Test
    void truckOffer_isPricedAsAWholeTruck_onTheLaneOfOurLoad() {
        Load load = new Load(new LoadDetails("Acme", true, SOFIA, BERLIN, DAY, new BigDecimal("6000"),
                LoadStatus.OPEN, null), "test");
        Offer ours = offer(99, OfferKind.TRUCK, SOFIA, null, DAY, 24000, null, 800);
        when(offers.findPriced(OfferKind.TRUCK, DAY.minusDays(30))).thenReturn(List.of(
                offer(1, OfferKind.TRUCK, SOFIA, BERLIN, DAY, 24000, null, 1.2 * KM),
                offer(2, OfferKind.TRUCK, SOFIA, BERLIN, DAY, 24000, null, 1.2 * KM),
                offer(3, OfferKind.TRUCK, SOFIA, BERLIN, DAY, 24000, null, 1.2 * KM)));

        var suggestion = advisor.suggest(ours, load).orElseThrow();

        assertThat(suggestion.price().doubleValue()).isCloseTo(1.2 * KM, within(10.0));
    }

    private static Offer offer(int id, OfferKind kind, String origin, String destination, LocalDate on, Integer kg,
            BodyType body, double price) {
        Offer offer = new Offer(new BoardOffer("ext-" + id, new OfferDetails(Board.OTHER, kind, "Acme", origin,
                destination, on, kg == null ? null : BigDecimal.valueOf(kg), BigDecimal.valueOf(price), null, null,
                null, body)));
        ReflectionTestUtils.setField(offer, "id", id);
        return offer;
    }
}
