package com.intermond.service;

import com.intermond.domain.Email;
import com.intermond.domain.MailContext;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailMessage;
import com.intermond.domain.MailText;
import com.intermond.domain.User;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import com.intermond.port.MailClient;
import com.intermond.repository.EmailRepository;
import com.intermond.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Reads the newest emails, has the model analyse those that are new or changed, then updates the to-dos. */
@Service
public class MailSyncService {

    private static final int SENT_SIZE = 100;
    private static final int PREVIEW_LENGTH = 200;
    private static final int REPLY_LENGTH = 2000;
    private static final Logger log = LoggerFactory.getLogger(MailSyncService.class);

    private final MailClient mailbox;
    private final AiAnalyzer analyzer;
    private final MailKindHandlers handlers;
    private final CompanyService companies;
    private final EmailRepository emails;
    private final UserRepository users;
    private final TodoSyncService todoSync;

    MailSyncService(MailClient mailbox, AiAnalyzer analyzer, MailKindHandlers handlers, CompanyService companies,
            EmailRepository emails, UserRepository users, TodoSyncService todoSync) {
        this.mailbox = mailbox;
        this.analyzer = analyzer;
        this.handlers = handlers;
        this.companies = companies;
        this.emails = emails;
        this.users = users;
        this.todoSync = todoSync;
    }

    /** Not one transaction: model calls are slow, and each finished email should be kept if a later one fails. */
    public void sync(String entraOid, int inboxSize) {
        User user = users.findByEntraOid(entraOid).orElseThrow();
        MailContext context = companies.mailContext();
        List<MailMessage> inbox = mailbox.inbox(entraOid, inboxSize);
        List<MailMessage> sent = mailbox.sent(entraOid, SENT_SIZE);
        Map<String, List<MailMessage>> replies = sent.stream()
                .filter(message -> message.conversationId() != null)
                .sorted(Comparator.comparing(MailMessage::time))
                .collect(Collectors.groupingBy(MailMessage::conversationId));
        for (MailMessage message : inbox) {
            try {
                analyseIfChanged(user, message, replies.getOrDefault(message.conversationId(), List.of()), context);
            } catch (AiException e) {
                log.warn("Email {} was not analysed, the next sync will try again", message.id(), e);
            }
        }
        todoSync.update(entraOid, inbox, sent);
    }

    private void analyseIfChanged(User user, MailMessage message, List<MailMessage> replies, MailContext context) {
        String subject = message.text().subject();
        MailText text = new MailText(subject, withReplies(message.text().body(), replies));
        String hash = sha256(subject + "\n" + text.body());
        Email email = emails.findById(message.id())
                .orElseGet(() -> new Email(message.id(), user, message.time()));
        if (hash.equals(email.getContentHash())) {
            return;
        }
        MailKind kind = analyzer.classify(text, context);
        Map<String, Object> data = handlers.find(kind)
                .map(handler -> handler.extract(text, context)).orElse(Map.of());
        email.analysed(subject, cut(message.text().body(), PREVIEW_LENGTH), hash, kind, data);
        emails.save(email);
    }

    /** Our replies are analysed and hashed with the email, so a new reply triggers a new analysis. */
    private static String withReplies(String body, List<MailMessage> replies) {
        return body + replies.stream()
                .map(r -> "\n\n--- Our reply sent " + r.time() + " ---\n" + cut(r.text().body(), REPLY_LENGTH))
                .collect(Collectors.joining());
    }

    private static String cut(String text, int limit) {
        return text.substring(0, Math.min(text.length(), limit));
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java runtime has SHA-256", e);
        }
    }
}
