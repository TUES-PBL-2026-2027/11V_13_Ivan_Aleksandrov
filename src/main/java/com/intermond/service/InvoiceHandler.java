package com.intermond.service;

import com.intermond.domain.Company;
import com.intermond.domain.Email;
import com.intermond.domain.Invoice;
import com.intermond.domain.InvoiceData;
import com.intermond.domain.MailContext;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailText;
import com.intermond.port.AiAnalyzer;
import com.intermond.repository.InvoiceRepository;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class InvoiceHandler implements MailKindHandler {

    private final AiAnalyzer analyzer;
    private final InvoiceRepository invoices;

    InvoiceHandler(AiAnalyzer analyzer, InvoiceRepository invoices) {
        this.analyzer = analyzer;
        this.invoices = invoices;
    }

    @Override
    public MailKind kind() {
        return MailKind.INVOICE;
    }

    @Override
    public Map<String, Object> extract(MailText mail, MailContext context) {
        InvoiceData data = analyzer.extractInvoice(mail, context);
        return new Fields().with("company", data.company()).with("amount", data.amount()).toMap();
    }

    @Override
    public void store(Email email, Company company, ConfirmationForm form) {
        invoices.save(new Invoice(company, email, form.amount()));
    }
}
