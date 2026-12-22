package com.intermond.service;

import com.intermond.domain.Company;
import com.intermond.domain.Email;
import com.intermond.domain.MailContext;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailText;
import java.util.Map;

/** Strategy for one kind of business email: which fields to read from it and what to store once confirmed. */
public interface MailKindHandler {

    MailKind kind();

    /** Field values by form field name. Fields the model was unsure about are left out. */
    Map<String, Object> extract(MailText mail, MailContext context);

    void store(Email email, Company company, ConfirmationForm form);
}
