package com.intermond.service;

import com.intermond.domain.Email;
import com.intermond.domain.MailMessage;
import com.intermond.port.MailClient;
import com.intermond.repository.EmailRepository;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

/** What the user sees of their mailbox. */
@Service
public class InboxService {

    /** One email with our replies, read live from the mailbox: we store only a preview. */
    public record Conversation(MailMessage message, List<MailMessage> replies) {
    }

    private final EmailRepository emails;
    private final MailClient mailbox;

    public InboxService(EmailRepository emails, MailClient mailbox) {
        this.emails = emails;
        this.mailbox = mailbox;
    }

    public List<Email> latest(String entraOid) {
        return emails.findByUserEntraOidOrderByReceivedAtDesc(entraOid, Limit.of(MailSyncService.INBOX_SIZE));
    }

    public Conversation open(String entraOid, String emailId) {
        MailMessage message = mailbox.message(entraOid, emailId);
        return new Conversation(message, message.conversationId() == null ? List.of()
                : mailbox.replies(entraOid, message.conversationId()));
    }
}
