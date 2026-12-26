package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.assertArg;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.intermond.domain.Company;
import com.intermond.domain.Email;
import com.intermond.domain.InvoiceData;
import com.intermond.domain.LoadData;
import com.intermond.domain.MailContext;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailText;
import com.intermond.domain.PendingConfirmation;
import com.intermond.domain.User;
import com.intermond.port.AiAnalyzer;
import com.intermond.repository.EmailRepository;
import com.intermond.repository.InvoiceRepository;
import com.intermond.repository.LoadRepository;
import com.intermond.repository.PendingConfirmationRepository;
import com.intermond.repository.RouteRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** With the real handlers, so what is read from an email and what is stored are tested together. */
class ConfirmationServiceTest {

    private final EmailRepository emails = mock(EmailRepository.class);
    private final PendingConfirmationRepository pending = mock(PendingConfirmationRepository.class);
    private final CompanyService companies = mock(CompanyService.class);
    private final AiAnalyzer analyzer = mock(AiAnalyzer.class);
    private final InvoiceRepository invoices = mock(InvoiceRepository.class);
    private final RouteRepository routes = mock(RouteRepository.class);
    private final LoadRepository loads = mock(LoadRepository.class);
    private final MailKindHandlers handlers = new MailKindHandlers(
            List.of(new InvoiceHandler(analyzer, invoices), new LoadHandler(analyzer, routes, loads)));
    private final ConfirmationService service = new ConfirmationService(emails, pending, companies, handlers);

    private final ConfirmationForm form = new ConfirmationForm("Acme", "Acme Ltd", new BigDecimal("99.90"),
            "Sofia", "Berlin", new BigDecimal("1200"));

    @Test
    void invoice_isStoredWithTheConfirmedAmount_notTheOneTheModelRead_andOnlyOnce() {
        email(MailKind.INVOICE, Map.of("amount", "10"));
        Company acme = new Company("Acme Ltd");
        when(companies.findOrRegister("Acme", "Acme Ltd")).thenReturn(acme);
        when(emails.markConfirmed("m1")).thenReturn(1, 0);

        service.confirm("oid", "m1", form);
        service.confirm("oid", "m1", form);

        verify(invoices).save(assertArg(invoice -> {
            assertThat(invoice.getAmount()).isEqualTo("99.90");
            assertThat(invoice.getCompany()).isSameAs(acme);
        }));
        verifyNoInteractions(routes);
        verify(pending).deleteById("m1");
    }

    @Test
    void unrelatedOrForeignEmail_cannotBeConfirmed_andRegistersNoCompany() {
        email(MailKind.UNRELATED, Map.of());

        assertThatThrownBy(() -> service.confirm("oid", "m1", form)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.confirm("other", "m1", form)).isInstanceOf(NotFoundException.class);

        verifyNoInteractions(companies, invoices, routes);
    }

    @Test
    void typedValues_overrideTheModels_evenWhenTheUserClearedAField() {
        Email email = email(MailKind.LOAD, Map.of("company", "Acme", "origin", "Sofia", "destination", "Berlin"));
        when(pending.findById("m1")).thenReturn(Optional.of(
                new PendingConfirmation(email, Map.of("origin", "Varna", "destination", ""))));

        assertThat(service.values(email)).containsOnly(
                Map.entry("company", "Acme"), Map.entry("origin", "Varna"), Map.entry("destination", ""));
    }

    @Test
    void readNumbers_areKeptInPlainNotation_andUnsureFieldsAreLeftOut() {
        when(analyzer.extractInvoice(any(), any())).thenReturn(new InvoiceData(null, new BigDecimal("1.2E+6")));
        when(analyzer.extractLoad(any(), any())).thenReturn(new LoadData("Acme", null, "Berlin", new BigDecimal("2E+4")));

        assertThat(read(MailKind.INVOICE)).isEqualTo(Map.of("amount", "1200000"));
        assertThat(read(MailKind.LOAD)).isEqualTo(
                Map.of("company", "Acme", "destination", "Berlin", "loadKg", "20000"));
    }

    private Map<String, Object> read(MailKind kind) {
        return handlers.find(kind).orElseThrow().extract(new MailText("s", "b"), new MailContext(null, List.of()));
    }

    private Email email(MailKind kind, Map<String, Object> data) {
        Email email = new Email("m1", new User("oid", "Ivan"), OffsetDateTime.now());
        email.analysed("Subject", "", "hash", kind, data);
        when(emails.findByIdAndUserEntraOid("m1", "oid")).thenReturn(Optional.of(email));
        return email;
    }
}
