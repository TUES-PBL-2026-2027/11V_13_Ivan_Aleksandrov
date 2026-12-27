package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.domain.Board;
import com.intermond.domain.BoardOffer;
import com.intermond.domain.BoardSearch;
import com.intermond.domain.Find;
import com.intermond.domain.Load;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.LoadStatus;
import com.intermond.domain.Offer;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.Truck;
import com.intermond.domain.TruckDetails;
import com.intermond.domain.TruckStatus;
import com.intermond.port.LoadBoard;
import com.intermond.repository.FindRepository;
import com.intermond.repository.LoadRepository;
import com.intermond.repository.OfferRepository;
import com.intermond.repository.TruckRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.ArgumentCaptor;

class MatchServiceTest {

    private static final LocalDate DAY = LocalDate.now().plusDays(10);

    private final OfferRepository offers = mock(OfferRepository.class);
    private final LoadRepository loads = mock(LoadRepository.class);
    private final TruckRepository trucks = mock(TruckRepository.class);
    private final FindRepository finds = mock(FindRepository.class);
    private final LoadBoard board = mock(LoadBoard.class);
    private final MatchService service = new MatchService(List.of(board), offers, loads, trucks, finds);

    @Test
    void loadOffer_fitsATruckOnlyIfWeightDateAndCountryFit() {
        Truck truck = truck("Sofia, BG", DAY, 10_000);

        assertThat(truckGets(truck, loadAt("Plovdiv, BG", null, 9_000))).isTrue();
        assertThat(truckGets(truck, loadAt("Plovdiv, BG", null, 12_000))).isFalse();
        assertThat(truckGets(truck, loadAt("Plovdiv, BG", DAY.minusDays(1), null))).isFalse();
        assertThat(truckGets(truck, loadAt("Plovdiv, BG", DAY, null))).isTrue();
        assertThat(truckGets(truck, loadAt("Berlin, DE", null, null))).isFalse();
    }

    @Test
    void unknownValues_fit() {
        assertThat(truckGets(truck("Sofia, BG", null, null), loadAt("Plovdiv, BG", null, 99_999))).isTrue();
        assertThat(truckGets(truck("", null, 10_000), loadAt("Berlin, DE", null, null))).isTrue();
        assertThat(truckGets(truck("Sofia, BG", null, 10_000), loadAt(null, null, null))).isTrue();
    }

    @Test
    void truckOffer_fitsALoadOnlyIfCapacityDateAndCountriesFit() {
        Load load = load("Ruse, BG", "Vienna, AT", DAY, 20_000);

        assertThat(loadGets(load, capacityOffer("Ruse, BG", null, DAY, 24_000))).isTrue();
        assertThat(loadGets(load, capacityOffer("Ruse, BG", null, DAY, 10_000))).isFalse();
        assertThat(loadGets(load, capacityOffer("Ruse, BG", null, DAY.plusDays(1), 24_000))).isFalse();
        assertThat(loadGets(load, capacityOffer("Bucharest, RO", null, DAY, 24_000))).isFalse();
        assertThat(loadGets(load, capacityOffer("Ruse, BG", "Rome, IT", DAY, 24_000))).isFalse();
        assertThat(loadGets(load, capacityOffer("Ruse, BG", "Graz, AT", DAY, 24_000))).isTrue();
    }

    @Test
    void unknownLoadValues_fit() {
        Load load = load(null, null, null, null);

        assertThat(loadGets(load, capacityOffer("Bucharest, RO", null, DAY, 1))).isTrue();
    }

    @Test
    void loadOffers_sameTownFirst_thenBestPriceForUs_atMostThree() {
        Truck truck = truck("Sofia, BG", null, null);
        when(trucks.findFree()).thenReturn(List.of(truck));
        when(loads.findOpen()).thenReturn(List.of());
        when(offers.findAvailable(any())).thenReturn(List.of(
                loadOffer("plovdiv", "Plovdiv, BG", null, null, 900),
                loadOffer("varna", "Varna, BG", null, null, 1_200),
                loadOffer("sofia", "Sofia, BG", null, null, 500),
                loadOffer("burgas", "Burgas, BG", null, null, null)));

        assertThat(offersFor(truck)).extracting(Offer::getExternalId).containsExactly("sofia", "varna", "plovdiv");
    }

    @Test
    void nullPriceComesLast() {
        Truck truck = truck("Sofia, BG", null, null);
        when(trucks.findFree()).thenReturn(List.of(truck));
        when(loads.findOpen()).thenReturn(List.of());
        when(offers.findAvailable(any())).thenReturn(List.of(
                loadOffer("burgas", "Burgas, BG", null, null, null),
                loadOffer("plovdiv", "Plovdiv, BG", null, null, 900)));

        assertThat(offersFor(truck)).extracting(Offer::getExternalId).containsExactly("plovdiv", "burgas");
    }

    @Test
    void truckOffers_sameTownFirst_thenCheapestForUs() {
        Load load = load("Ruse, BG", "Vienna, AT", DAY, 20_000);
        when(trucks.findFree()).thenReturn(List.of());
        when(loads.findOpen()).thenReturn(List.of(load));
        when(offers.findAvailable(any())).thenReturn(List.of(
                truckOffer("dear", "Ruse, BG", null, DAY, 24_000, 800),
                truckOffer("cheap", "Gabrovo, BG", null, DAY, 24_000, 600),
                truckOffer("other", "Gabrovo, BG", null, DAY, 24_000, 100)));

        assertThat(offersFor(load)).extracting(Offer::getExternalId).containsExactly("dear", "other", "cheap");
    }

    @Test
    void refresh_searchesEveryBoard_andAFailingBoardDoesNotStopTheOthers() {
        LoadBoard broken = mock(LoadBoard.class);
        LoadBoard working = mock(LoadBoard.class);
        when(broken.search(any())).thenThrow(new IllegalStateException("board down"));
        when(working.search(any())).thenReturn(List.of(new BoardOffer("x1", pasted("Plovdiv, BG", null, 900))));
        when(trucks.findFree()).thenReturn(List.of(truck("Sofia, BG", null, null)));
        when(loads.findOpen()).thenReturn(List.of());
        when(offers.findByDetailsBoardAndExternalId(any(), any())).thenReturn(Optional.empty());
        when(offers.save(any())).thenAnswer(call -> call.getArgument(0));

        new MatchService(List.of(broken, working), offers, loads, trucks, finds).refresh();

        verify(broken, atLeastOnce()).search(any());
        verify(working, atLeastOnce()).search(any());
        verify(offers, atLeastOnce()).save(any());
    }

    @Test
    void refresh_updatesAKnownOffer() {
        OfferDetails newer = pasted("Plovdiv, BG", null, 950);
        Offer known = new Offer(new BoardOffer("x1", pasted("Plovdiv, BG", null, 900)));
        when(board.search(any())).thenReturn(List.of(new BoardOffer("x1", newer)));
        when(trucks.findFree()).thenReturn(List.of(truck("Sofia, BG", null, null)));
        when(loads.findOpen()).thenReturn(List.of());
        when(offers.findByDetailsBoardAndExternalId(any(), eq("x1"))).thenReturn(Optional.of(known));

        service.refresh();

        assertThat(known.getDetails()).isEqualTo(newer);
    }

    @Test
    void refresh_searchesFromTheLaterOfTodayAndTheFreeDate() {
        LocalDate today = LocalDate.now();
        Truck later = truck("Sofia, BG", today.plusDays(10), null);
        Truck earlier = truck("Plovdiv, BG", today.minusYears(1), null);
        when(trucks.findFree()).thenReturn(List.of(later, earlier));
        when(loads.findOpen()).thenReturn(List.of(load("Ruse, BG", "Vienna, AT", today.plusDays(5), 20_000)));

        service.refresh();

        ArgumentCaptor<BoardSearch> captor = ArgumentCaptor.forClass(BoardSearch.class);
        verify(board, atLeastOnce()).search(captor.capture());
        List<BoardSearch> searches = captor.getAllValues();
        assertThat(searches).anySatisfy(s -> {
            assertThat(s.kind()).isEqualTo(OfferKind.LOAD);
            assertThat(s.origin()).isEqualTo("Sofia, BG");
            assertThat(s.from()).isEqualTo(today.plusDays(10));
        });
        assertThat(searches).anySatisfy(s -> {
            assertThat(s.origin()).isEqualTo("Plovdiv, BG");
            assertThat(s.from()).isEqualTo(today);
        });
        assertThat(searches).anySatisfy(s -> {
            assertThat(s.kind()).isEqualTo(OfferKind.TRUCK);
            assertThat(s.origin()).isEqualTo("Ruse, BG");
            assertThat(s.destination()).isEqualTo("Vienna, AT");
            assertThat(s.from()).isEqualTo(today.plusDays(5));
            assertThat(s.weightKg()).isEqualByComparingTo("20000");
        });
    }

    @Test
    void addPasted_refusesALoadWithoutADestination() {
        OfferDetails noDestination = pasted("Sofia, BG", null, null);

        assertThatThrownBy(() -> service.addPasted(noDestination)).isInstanceOf(RefusedException.class);
        verify(offers, never()).save(any());
    }

    @Test
    void addPasted_savesTheOffer_andSaysWhetherItIsAmongTheBest() {
        List<Offer> saved = new ArrayList<>();
        when(offers.save(any())).thenAnswer(call -> {
            saved.add(call.getArgument(0));
            ReflectionTestUtils.setField(saved.get(saved.size() - 1), "id", saved.size());
            return call.getArgument(0);
        });
        when(offers.findAvailable(any())).thenAnswer(call -> saved);
        when(trucks.findFree()).thenReturn(List.of(truck("Sofia, BG", null, 10_000)));
        when(loads.findOpen()).thenReturn(List.of());

        assertThat(service.addPasted(pasted("Plovdiv, BG", "Berlin, DE", 9_000))).isTrue();
        assertThat(service.addPasted(pasted("Plovdiv, BG", "Berlin, DE", 12_000))).isFalse();
        assertThat(saved).hasSize(2);
    }

    @Test
    void dismiss_hidesTheOffer() {
        Offer offer = loadOffer("x", "Plovdiv, BG", null, null, 900);
        when(offers.findById(5)).thenReturn(Optional.of(offer));

        service.dismiss(5);

        assertThat(offer.isDismissed()).isTrue();
    }

    @Test
    void loadOffer_fromAnotherCountry_fitsOnlyWithin300Km() {
        Truck truck = truck("Sofia, BG", DAY, 10_000);

        assertThat(truckGets(truck, loadAt("Skopje, MK", null, null))).isTrue();
        assertThat(truckGets(truck, loadAt("Berlin, DE", null, null))).isFalse();
    }

    @Test
    void rejectedOffers_comeLast() {
        Truck truck = truck("Sofia, BG", null, null);
        Offer rejected = loadOffer("rejected", "Sofia, BG", null, null, 900);
        Offer waiting = loadOffer("waiting", "Sofia, BG", null, null, 800);
        Offer other = loadOffer("other", "Sofia, BG", null, null, 700);
        ReflectionTestUtils.setField(truck, "id", 1);
        ReflectionTestUtils.setField(rejected, "id", 1);
        ReflectionTestUtils.setField(waiting, "id", 2);
        ReflectionTestUtils.setField(other, "id", 3);
        Find find = new Find(rejected, truck, null);
        find.judge(false, "Too far away.");
        when(trucks.findFree()).thenReturn(List.of(truck));
        when(loads.findOpen()).thenReturn(List.of());
        when(offers.findAvailable(any())).thenReturn(List.of(rejected, waiting, other));
        when(finds.findCurrent(any())).thenReturn(List.of(find));

        assertThat(offersFor(truck)).extracting(Offer::getExternalId).containsExactly("waiting", "other", "rejected");
    }

    /** Whether the truck is among the matches for the offer, when nothing else is open. */
    private boolean truckGets(Truck truck, Offer offer) {
        when(trucks.findFree()).thenReturn(List.of(truck));
        when(loads.findOpen()).thenReturn(List.of());
        when(offers.findAvailable(any())).thenReturn(List.of(offer));
        return !offersFor(truck).isEmpty();
    }

    /** Whether the load is among the matches for the offer, when nothing else is open. */
    private boolean loadGets(Load load, Offer offer) {
        when(trucks.findFree()).thenReturn(List.of());
        when(loads.findOpen()).thenReturn(List.of(load));
        when(offers.findAvailable(any())).thenReturn(List.of(offer));
        return !offersFor(load).isEmpty();
    }

    private List<Offer> offersFor(Truck truck) {
        return service.matches().stream().filter(match -> match.truck() == truck)
                .flatMap(match -> match.offers().stream()).toList();
    }

    private List<Offer> offersFor(Load load) {
        return service.matches().stream().filter(match -> match.load() == load)
                .flatMap(match -> match.offers().stream()).toList();
    }

    private static Truck truck(String location, LocalDate freeFrom, Integer capacity) {
        return new Truck(new TruckDetails("CB1234AB", "Van", location, freeFrom,
                capacity == null ? null : BigDecimal.valueOf(capacity), TruckStatus.FREE, null), "test");
    }

    private static Load load(String origin, String destination, LocalDate pickup, Integer weight) {
        return new Load(new LoadDetails("Acme", true, origin, destination, pickup,
                weight == null ? null : BigDecimal.valueOf(weight), LoadStatus.OPEN, null), "test");
    }

    private static Offer offer(String id, OfferKind kind, String origin, String destination, LocalDate available,
            Integer weight, Integer price) {
        return new Offer(new BoardOffer(id, new OfferDetails(Board.OTHER, kind, "Acme", origin, destination, available,
                weight == null ? null : BigDecimal.valueOf(weight), price == null ? null : BigDecimal.valueOf(price),
                null, null, null, null)));
    }

    private static Offer loadOffer(String id, String origin, LocalDate available, Integer weight, Integer price) {
        return offer(id, OfferKind.LOAD, origin, null, available, weight, price);
    }

    private static Offer loadAt(String origin, LocalDate available, Integer weight) {
        return loadOffer("offer", origin, available, weight, null);
    }

    private static Offer truckOffer(String id, String origin, String destination, LocalDate available, Integer weight,
            Integer price) {
        return offer(id, OfferKind.TRUCK, origin, destination, available, weight, price);
    }

    private static Offer capacityOffer(String origin, String destination, LocalDate available, Integer capacity) {
        return truckOffer("offer", origin, destination, available, capacity, null);
    }

    private static OfferDetails pasted(String origin, String destination, Integer weight) {
        return new OfferDetails(Board.OTHER, OfferKind.LOAD, "Acme", origin, destination, null,
                weight == null ? null : BigDecimal.valueOf(weight), new BigDecimal("900"), null, null, null, null);
    }
}
