package com.intermond.repository;

import com.intermond.domain.Truck;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface TruckRepository extends Repository<Truck, Integer> {

    /** Free first, then busy, then in service; then by id. */
    @Query("""
            select t from Truck t
            order by case t.details.status when com.intermond.domain.TruckStatus.FREE then 0
                when com.intermond.domain.TruckStatus.BUSY then 1 else 2 end, t.id""")
    List<Truck> findAll();

    @Query("""
            select t from Truck t where t.details.status = com.intermond.domain.TruckStatus.FREE
            order by t.id""")
    List<Truck> findFree();

    Optional<Truck> findById(Integer id);

    Truck save(Truck truck);
}
