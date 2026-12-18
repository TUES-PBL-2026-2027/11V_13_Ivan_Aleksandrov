package com.intermond.repository;

import com.intermond.domain.Route;
import org.springframework.data.repository.Repository;

public interface RouteRepository extends Repository<Route, Integer> {

    Route save(Route route);
}
