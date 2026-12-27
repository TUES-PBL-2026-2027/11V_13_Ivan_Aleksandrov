package com.intermond.infrastructure.board;

import com.intermond.domain.Board;
import com.intermond.domain.BodyType;
import com.intermond.domain.BoardOffer;
import com.intermond.domain.BoardSearch;
import com.intermond.domain.Distances;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.TruckShare;
import com.intermond.port.LoadBoard;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.stream.IntStream;

/** Four invented offers per search, the third without a price; the same every time for the same search. */
class SampleBoard implements LoadBoard {

    private static final List<String> TOWNS = List.of("Sofia, BG", "Plovdiv, BG", "Varna, BG", "Berlin, DE",
            "Hamburg, DE", "Munich, DE", "Bucharest, RO", "Istanbul, TR", "Vienna, AT", "Milan, IT", "Prague, CZ");

    private final Board board;
    private final int number;

    SampleBoard(Board board, int number) {
        this.board = board;
        this.number = number;
    }

    @Override
    public List<BoardOffer> search(BoardSearch search) {
        String key = board.name() + "|" + number + "|" + search.kind() + "|" + search.origin() + "|"
                + search.destination() + "|" + search.from() + "|" + search.weightKg();
        Random random = new Random(key.hashCode());
        return IntStream.rangeClosed(1, 4).mapToObj(index -> offer(search, index, random)).toList();
    }

    private BoardOffer offer(BoardSearch search, int index, Random random) {
        String externalId = String.join("|", board.name(), String.valueOf(number), search.kind().name(),
                Objects.toString(search.origin(), ""), Objects.toString(search.destination(), ""),
                Objects.toString(search.from(), ""), Objects.toString(search.weightKg(), ""), String.valueOf(index));
        boolean truck = search.kind() == OfferKind.TRUCK;
        BigDecimal weight = weight(search, truck, random);
        LocalDate date = truck || search.from() == null ? search.from()
                : search.from().plusDays(random.nextInt(2));
        String destination = search.destination() != null
                ? search.destination() : townOtherThan(search.origin(), random);
        double share = truck ? 1 : TruckShare.of(weight);
        BigDecimal price = index == 3 ? null : price(search.origin(), destination, share, random);
        return new BoardOffer(externalId, new OfferDetails(board, search.kind(),
                truck ? "Sample Carrier 1" : "Sample Client 1", search.origin(), destination, date, weight, price,
                "Sample contact", "+359 2 000 0001", "contact1@example.com", bodyType(random)));
    }

    private static String townOtherThan(String origin, Random random) {
        List<String> others = TOWNS.stream().filter(town -> !town.equals(origin)).toList();
        return others.get(random.nextInt(others.size()));
    }

    /** A truck has at least the searched capacity; a load weighs at most the searched weight. */
    private static BigDecimal weight(BoardSearch search, boolean truck, Random random) {
        long searched = search.weightKg() == null ? 0 : search.weightKg().longValue();
        long kg = truck
                ? (searched == 0 ? 10_000 : searched) + random.nextInt(1_000, 15_000)
                : searched == 0 ? random.nextInt(1_000, 24_000)
                : searched / 2 + random.nextInt(0, (int) (searched / 2) + 1);
        return BigDecimal.valueOf(kg);
    }

    /** Km x a factor from 1.05 to 1.55 x the part of the truck, rounded to 10 EUR; 800 km if the towns are unknown. */
    private static BigDecimal price(String origin, String destination, double share, Random random) {
        int km = Distances.km(origin, destination).orElse(800);
        double factor = 1.05 + random.nextDouble() * 0.5;
        return BigDecimal.valueOf(Math.max(10, Math.round(km * factor * share / 10) * 10));
    }

    /** Mostly tilt, some refrigerated, some unknown. */
    private static BodyType bodyType(Random random) {
        int roll = random.nextInt(10);
        return roll == 0 ? BodyType.REFRIGERATED : roll == 1 ? null : BodyType.TILT;
    }
}
