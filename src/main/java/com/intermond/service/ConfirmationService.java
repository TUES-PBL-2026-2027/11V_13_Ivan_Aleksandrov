package com.intermond.service;

import com.intermond.domain.Email;
import com.intermond.domain.PendingConfirmation;
import com.intermond.repository.EmailRepository;
import com.intermond.repository.PendingConfirmationRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The user's check of what the model read: values stay unconfirmed until saved here. */
@Service
public class ConfirmationService {

    private final EmailRepository emails;
    private final PendingConfirmationRepository pending;
    private final CompanyService companies;
    private final MailKindHandlers handlers;

    ConfirmationService(EmailRepository emails, PendingConfirmationRepository pending, CompanyService companies,
            MailKindHandlers handlers) {
        this.emails = emails;
        this.pending = pending;
        this.companies = companies;
        this.handlers = handlers;
    }

    public Email email(String entraOid, String emailId) {
        return emails.findByIdAndUserEntraOid(emailId, entraOid).orElseThrow(NotFoundException::new);
    }

    /** The model's values, overridden by what the user typed earlier without saving. */
    public Map<String, Object> values(Email email) {
        Map<String, Object> values = new HashMap<>(email.getData());
        pending.findById(email.getId()).ifPresent(p -> values.putAll(p.getData()));
        return values;
    }

    public List<Email> pendingEmails(String entraOid) {
        return pending.findPendingEmails(entraOid);
    }

    public long pendingCount(String entraOid) {
        return pending.countByEmailUserEntraOid(entraOid);
    }

    @Transactional
    public void keepForLater(String entraOid, String emailId, Map<String, String> typed) {
        Email email = email(entraOid, emailId);
        if (email.isConfirmed()) {
            return;
        }
        pending.findById(emailId).ifPresentOrElse(p -> p.replace(typed),
                () -> pending.save(new PendingConfirmation(email, typed)));
    }

    /** Confirming the same email again changes nothing. */
    @Transactional
    public void confirm(String entraOid, String emailId, ConfirmationForm form) {
        Email email = email(entraOid, emailId);
        MailKindHandler handler = handlers.find(email.getKind()).orElseThrow(NotFoundException::new);
        if (emails.markConfirmed(emailId) == 0) {
            return;
        }
        handler.store(email, companies.findOrRegister(form.company(), form.newCompany()), form);
        pending.deleteById(emailId);
    }
}
