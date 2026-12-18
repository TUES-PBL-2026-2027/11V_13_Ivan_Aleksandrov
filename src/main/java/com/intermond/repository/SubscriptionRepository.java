package com.intermond.repository;

import com.intermond.domain.Subscription;
import com.intermond.domain.User;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface SubscriptionRepository extends Repository<Subscription, String> {

    Optional<Subscription> findById(String id);

    List<Subscription> findByExpiresAtBefore(OffsetDateTime time);

    Subscription save(Subscription subscription);

    void delete(Subscription subscription);

    void deleteByUser(User user);
}
