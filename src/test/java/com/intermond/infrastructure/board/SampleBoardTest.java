package com.intermond.infrastructure.board;

import static org.assertj.core.api.Assertions.assertThat;

import com.intermond.domain.Board;
import com.intermond.domain.BoardOffer;
import com.intermond.domain.BoardSearch;
import com.intermond.domain.Distances;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.TruckShare;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SampleBoardTest {

    private static final LocalDate FROM = LocalDate.of(2027, 1, 4);
    private static final BigDecimal WEIGHT = new BigDecimal("12000");

    @ParameterizedTest
    @EnumSource(OfferKind.class)
    void offers_startAtTheSearchedOrigin_andFitTheSearch(OfferKind kind) {
        var search = new BoardSearch(kind, "Sofia, BG", "Berlin, DE", FROM, WEIGHT);

        List<BoardOffer> found = new SampleBoard(Board.TIMOCOM, 1).search(search);

        assertThat(found).hasSize(4);
        for (BoardOffer offer : found) {
            OfferDetails details = offer.details();
            assertThat(details.origin()).isEqualTo("Sofia, BG");
            assertThat(details.phone()).isEqualTo("+359 2 000 0001");
            assertThat(details.email()).isEqualTo("contact1@example.com");
            if (details.kind() == OfferKind.TRUCK) {
                assertThat(details.company()).isEqualTo("Sample Carrier 1");
                assertThat(details.availableOn()).isEqualTo(FROM);
                assertThat(details.weightKg()).isGreaterThanOrEqualTo(WEIGHT);
            } else {
                assertThat(details.company()).isEqualTo("Sample Client 1");
                assertThat(details.availableOn()).isIn(FROM, FROM.plusDays(1));
                assertThat(details.weightKg()).isLessThanOrEqualTo(WEIGHT);
                assertThat(details.destination()).isNotBlank();
            }
        }
        assertThat(found.get(2).details().price()).isNull();
        assertThat(found).filteredOn(offer -> offer.details().price() != null).hasSize(3);
    }

    @Test
    void aLoadSearchWithADestination_givesLoadsToThatDestination() {
        var search = new BoardSearch(OfferKind.LOAD, "Sofia, BG", "Berlin, DE", FROM, WEIGHT);

        assertThat(new SampleBoard(Board.TIMOCOM, 1).search(search))
                .allSatisfy(offer -> assertThat(offer.details().destination()).isEqualTo("Berlin, DE"));
    }

    @Test
    void loadPrices_areDistanceTimesAPrice_timesThePartOfTheTruck() {
        var search = new BoardSearch(OfferKind.LOAD, "Sofia, BG", "Berlin, DE", FROM, WEIGHT);

        for (BoardOffer offer : new SampleBoard(Board.TIMOCOM, 1).search(search)) {
            OfferDetails d = offer.details();
            if (d.price() == null) {
                continue;
            }
            double km = Distances.km(d.origin(), d.destination()).orElse(800);
            double share = TruckShare.of(d.weightKg());
            assertThat(d.price().doubleValue()).isBetween(km * 1.05 * share - 10, km * 1.55 * share + 10);
        }
    }

    @Test
    void truckPrices_areDistanceTimesAPrice() {
        var search = new BoardSearch(OfferKind.TRUCK, "Sofia, BG", "Berlin, DE", FROM, WEIGHT);

        for (BoardOffer offer : new SampleBoard(Board.TIMOCOM, 1).search(search)) {
            OfferDetails d = offer.details();
            if (d.price() == null) {
                continue;
            }
            double km = Distances.km(d.origin(), d.destination()).orElse(800);
            assertThat(d.price().doubleValue()).isBetween(km * 1.05 - 10, km * 1.55 + 10);
        }
    }

    @Test
    void sameSearch_givesTheSameIds() {
        var search = new BoardSearch(OfferKind.LOAD, "Sofia, BG", "Berlin, DE", FROM, WEIGHT);
        var board = new SampleBoard(Board.TIMOCOM, 1);

        assertThat(ids(board.search(search))).isEqualTo(ids(board.search(search)));
    }

    @Test
    void anotherDestination_givesOtherIds() {
        var board = new SampleBoard(Board.TIMOCOM, 1);
        var toBerlin = new BoardSearch(OfferKind.LOAD, "Sofia, BG", "Berlin, DE", FROM, WEIGHT);
        var toVienna = new BoardSearch(OfferKind.LOAD, "Sofia, BG", "Vienna, AT", FROM, WEIGHT);

        assertThat(ids(board.search(toVienna))).doesNotContainAnyElementsOf(ids(board.search(toBerlin)));
    }

    @Test
    void differentBoards_giveDifferentIds() {
        var search = new BoardSearch(OfferKind.LOAD, "Sofia, BG", "Berlin, DE", FROM, WEIGHT);

        assertThat(ids(new SampleBoard(Board.TIMOCOM, 1).search(search)))
                .doesNotContainAnyElementsOf(ids(new SampleBoard(Board.TRANS_EU, 2).search(search)));
    }

    private static List<String> ids(List<BoardOffer> offers) {
        return offers.stream().map(BoardOffer::externalId).toList();
    }
}
