package com.intermond.repository;

import com.intermond.domain.Subscription;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

public interface SubscriptionRepository extends Repository<Subscription, String> {

    @EntityGraph(attributePaths = "user")
    Optional<Subscription> findById(String id);

    @EntityGraph(attributePaths = "user")
    List<Subscription> findByExpiresAtBefore(OffsetDateTime time);

    Subscription save(Subscription subscription);

    void delete(Subscription subscription);

    @Transactional
    void deleteByUserEntraOid(String entraOid);
}
