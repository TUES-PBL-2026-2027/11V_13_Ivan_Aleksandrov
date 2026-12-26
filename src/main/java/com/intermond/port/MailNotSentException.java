package com.intermond.port;

/** Outlook refused to send the email. */
public class MailNotSentException extends RuntimeException {

    public MailNotSentException(Throwable cause) {
        super("The email was not sent", cause);
    }
}
