package com.intermond.repository;

import com.intermond.domain.Board;
import com.intermond.domain.Offer;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface OfferRepository extends Repository<Offer, Integer> {

    Optional<Offer> findByDetailsBoardAndExternalId(Board board, String externalId);

    Optional<Offer> findById(Integer id);

    /** Not dismissed, not out of date, and without a deal that is not dropped. */
    @Query("""
            select o from Offer o where o.dismissed = false
            and (o.details.availableOn is null or o.details.availableOn >= :today)
            and not exists (select d from Deal d where d.offer = o
                and d.status <> com.intermond.domain.DealStatus.DROPPED)
            order by o.id""")
    List<Offer> findAvailable(LocalDate today);

    Offer save(Offer offer);
}
