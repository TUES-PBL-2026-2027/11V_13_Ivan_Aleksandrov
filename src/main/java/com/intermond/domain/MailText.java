package com.intermond.domain;

/** The part of an email the model reads. */
public record MailText(String subject, String body) {

    /** The first characters of the body, to keep prompts and previews short. */
    public String bodyStart(int limit) {
        return body.substring(0, Math.min(body.length(), limit));
    }
}
