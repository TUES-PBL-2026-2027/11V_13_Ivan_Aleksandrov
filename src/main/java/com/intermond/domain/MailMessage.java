package com.intermond.domain;

import java.time.OffsetDateTime;

/** An email as it is in the mailbox. Time is when it was received, or sent if it is one of ours. */
public record MailMessage(String id, String conversationId, OffsetDateTime time, MailText text) {
}
