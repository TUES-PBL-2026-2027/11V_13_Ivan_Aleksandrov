package com.intermond.repository;

import com.intermond.domain.Email;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.repository.Repository;

public interface EmailRepository extends Repository<Email, String> {

    Optional<Email> findById(String id);

    Optional<Email> findByIdAndUserEntraOid(String id, String entraOid);

    /** The inbox list shown on the mail page, newest first. */
    List<Email> findByUserEntraOidOrderByReceivedAtDesc(String entraOid, Limit limit);

    Email save(Email email);
}
