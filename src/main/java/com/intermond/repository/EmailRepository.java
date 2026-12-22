package com.intermond.repository;

import com.intermond.domain.Email;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface EmailRepository extends Repository<Email, String> {

    Optional<Email> findById(String id);

    Optional<Email> findByIdAndUserEntraOid(String id, String entraOid);

    /** The inbox list shown on the mail page, newest first. */
    List<Email> findByUserEntraOidOrderByReceivedAtDesc(String entraOid, Limit limit);

    Email save(Email email);

    /** Returns 0 if it already was confirmed, also when two requests arrive at once. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update emails set confirmed = true where id = :id and not confirmed", nativeQuery = true)
    int markConfirmed(String id);
}
