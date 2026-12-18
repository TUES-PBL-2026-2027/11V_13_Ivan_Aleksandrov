package com.intermond.repository;

import com.intermond.domain.SyncState;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface SyncStateRepository extends Repository<SyncState, Integer> {

    Optional<SyncState> findById(Integer userId);

    SyncState save(SyncState state);
}
