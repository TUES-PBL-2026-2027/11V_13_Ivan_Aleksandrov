package com.intermond.port;

import com.intermond.domain.MailMessage;
import java.util.List;

/** Reads and sends a user's mail. Methods throw {@link NotSignedInException} if the user must sign in again. */
public interface MailClient {

    /** Newest received emails. */
    List<MailMessage> inbox(String entraOid, int limit);

    /** Newest emails sent by the user. */
    List<MailMessage> sent(String entraOid, int limit);

    MailMessage message(String entraOid, String messageId);

    /** The user's own replies in one conversation, oldest first. */
    List<MailMessage> replies(String entraOid, String conversationId);

    /** Throws {@link MailNotSentException} if Outlook refuses. */
    void send(String entraOid, String to, String subject, String text);
}
