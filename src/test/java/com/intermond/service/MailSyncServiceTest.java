package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.domain.Email;
import com.intermond.domain.InvoiceData;
import com.intermond.domain.MailContext;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailMessage;
import com.intermond.domain.MailText;
import com.intermond.domain.User;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import com.intermond.port.MailClient;
import com.intermond.repository.EmailRepository;
import com.intermond.repository.InvoiceRepository;
import com.intermond.repository.UserRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MailSyncServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-22T10:00:00Z");

    private final MailClient mailbox = mock(MailClient.class);
    private final AiAnalyzer analyzer = mock(AiAnalyzer.class);
    private final CompanyService companies = mock(CompanyService.class);
    private final EmailRepository emails = mock(EmailRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final Map<String, Email> saved = new HashMap<>();
    private final MailSyncService service = new MailSyncService(mailbox, analyzer,
            new MailKindHandlers(List.of(new InvoiceHandler(analyzer, mock(InvoiceRepository.class)))),
            companies, emails, users, mock(TodoSyncService.class));

    @BeforeEach
    void setUp() {
        when(users.findByEntraOid("oid")).thenReturn(Optional.of(new User("oid", "Ivan")));
        when(companies.mailContext()).thenReturn(new MailContext("Us", List.of()));
        when(emails.findById(any())).thenAnswer(call -> Optional.ofNullable(saved.get(call.<String>getArgument(0))));
        when(emails.save(any())).thenAnswer(call -> {
            Email email = call.getArgument(0);
            saved.put(email.getId(), email);
            return email;
        });
    }

    @Test
    void invoice_isExtractedAndSaved_withoutUnsureFields() {
        inbox(mail("m1", "pay us"));
        when(analyzer.classify(any(), any())).thenReturn(MailKind.INVOICE);
        when(analyzer.extractInvoice(any(), any())).thenReturn(new InvoiceData(null, new BigDecimal("1.2E+6")));

        service.sync("oid", 20);

        verify(mailbox).inbox("oid", 20);
        assertThat(saved.get("m1").getKind()).isEqualTo(MailKind.INVOICE);
        assertThat(saved.get("m1").getData()).isEqualTo(Map.of("amount", "1200000"));
    }

    @Test
    void unchangedEmail_isNotAnalysedAgain_untilWeReply() {
        inbox(mail("m1", "hello"));
        when(analyzer.classify(any(), any())).thenReturn(MailKind.UNRELATED);

        service.sync("oid", 10);
        service.sync("oid", 10);
        verify(analyzer, times(1)).classify(any(), any());

        when(mailbox.sent(any(), anyInt())).thenReturn(List.of(mail("s1", "our answer")));
        service.sync("oid", 10);
        verify(analyzer).classify(argThat(text -> text.body().contains("our answer")), any());
        verify(analyzer, never()).extractInvoice(any(), any());
    }

    @Test
    void failedAnalysis_doesNotStopTheOthers_andIsRetried() {
        inbox(mail("bad", "x"), mail("good", "y"));
        when(analyzer.classify(any(), any())).thenThrow(new AiException("refused")).thenReturn(MailKind.UNRELATED);

        service.sync("oid", 10);
        assertThat(saved).containsOnlyKeys("good");

        service.sync("oid", 10);
        assertThat(saved).containsOnlyKeys("good", "bad");
    }

    private void inbox(MailMessage... messages) {
        when(mailbox.inbox(any(), anyInt())).thenReturn(List.of(messages));
    }

    private static MailMessage mail(String id, String body) {
        return new MailMessage(id, "conversation", NOW, new MailText("Subject", body));
    }
}
