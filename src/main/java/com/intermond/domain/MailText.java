package com.intermond.domain;

/** The part of an email the model reads. */
public record MailText(String subject, String body) {

    /** Postgres cannot store the NUL character, and one such email would stop the whole sync. */
    public MailText {
        subject = subject.replace("\0", "");
        body = body.replace("\0", "");
    }

    /** The first characters of the body, to keep prompts and previews short. Never ends in half an emoji. */
    public String bodyStart(int limit) {
        if (body.length() <= limit) {
            return body;
        }
        return body.substring(0, Character.isHighSurrogate(body.charAt(limit - 1)) ? limit - 1 : limit);
    }
}
