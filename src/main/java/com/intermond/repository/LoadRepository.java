package com.intermond.repository;

import com.intermond.domain.Load;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface LoadRepository extends Repository<Load, Integer> {

    /** Open first, then assigned, then done; then by pickup date, nulls last. */
    @Query("""
            select l from Load l
            order by case l.details.status when com.intermond.domain.LoadStatus.OPEN then 0
                when com.intermond.domain.LoadStatus.ASSIGNED then 1 else 2 end,
                l.details.pickupOn asc nulls last, l.id""")
    List<Load> findAll();

    @Query("""
            select l from Load l where l.details.status = com.intermond.domain.LoadStatus.OPEN
            order by l.id""")
    List<Load> findOpen();

    Optional<Load> findById(Integer id);

    Load save(Load load);
}
