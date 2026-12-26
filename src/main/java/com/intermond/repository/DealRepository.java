package com.intermond.repository;

import com.intermond.domain.Deal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface DealRepository extends Repository<Deal, Integer> {

    /** Not dropped, and not agreed with a load that is done; newest first. */
    @Query("""
            select d from Deal d join fetch d.offer join fetch d.user
            left join fetch d.load l left join fetch d.truck
            where d.status <> com.intermond.domain.DealStatus.DROPPED
            and (d.status <> com.intermond.domain.DealStatus.AGREED or l is null
                or l.details.status <> com.intermond.domain.LoadStatus.DONE)
            order by d.createdAt desc, d.id desc""")
    List<Deal> findActive();

    @Query("""
            select d from Deal d join fetch d.offer join fetch d.user
            left join fetch d.load left join fetch d.truck where d.id = :id""")
    Optional<Deal> findWithAllById(Integer id);

    Deal save(Deal deal);

    Deal saveAndFlush(Deal deal);
}
