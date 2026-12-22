package com.intermond.repository;

import com.intermond.domain.Email;
import com.intermond.domain.PendingConfirmation;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface PendingConfirmationRepository extends Repository<PendingConfirmation, String> {

    Optional<PendingConfirmation> findById(String emailId);

    @Query("""
            select e from PendingConfirmation p join p.email e
            where e.user.entraOid = :entraOid order by e.receivedAt""")
    List<Email> findPendingEmails(String entraOid);

    long countByEmailUserEntraOid(String entraOid);

    PendingConfirmation save(PendingConfirmation pending);

    void deleteById(String emailId);
}
