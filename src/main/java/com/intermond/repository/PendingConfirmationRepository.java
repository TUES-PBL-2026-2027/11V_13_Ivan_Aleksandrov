package com.intermond.repository;

import com.intermond.domain.PendingConfirmation;
import com.intermond.domain.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface PendingConfirmationRepository extends Repository<PendingConfirmation, String> {

    Optional<PendingConfirmation> findById(String emailId);

    List<PendingConfirmation> findByEmailUserOrderByEmailReceivedAt(User user);

    long countByEmailUser(User user);

    PendingConfirmation save(PendingConfirmation pending);

    void deleteById(String emailId);
}
