package com.intermond.repository;

import com.intermond.domain.Find;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface FindRepository extends Repository<Find, Integer> {

    /** Finds of offers that are not dismissed and not out of date. */
    @Query("""
            select f from Find f join fetch f.offer left join fetch f.truck left join fetch f.load
            where f.offer.dismissed = false
            and (f.offer.details.availableOn is null or f.offer.details.availableOn >= :today)""")
    List<Find> findCurrent(LocalDate today);

    @Query("""
            select f from Find f join fetch f.offer left join fetch f.truck left join fetch f.load
            where f.offer.id = :offerId and f.truck.id = :truckId""")
    Optional<Find> findByOfferIdAndTruckId(Integer offerId, Integer truckId);

    @Query("""
            select f from Find f join fetch f.offer left join fetch f.truck left join fetch f.load
            where f.offer.id = :offerId and f.load.id = :loadId""")
    Optional<Find> findByOfferIdAndLoadId(Integer offerId, Integer loadId);

    Find save(Find find);
}
