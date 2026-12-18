package com.intermond.repository;

import com.intermond.domain.Email;
import com.intermond.domain.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.repository.Repository;

public interface EmailRepository extends Repository<Email, String> {

    Optional<Email> findById(String id);

    /** The inbox list shown on the mail page, newest first. */
    List<Email> findByUserOrderByReceivedAtDesc(User user, Limit limit);

    Email save(Email email);
}
