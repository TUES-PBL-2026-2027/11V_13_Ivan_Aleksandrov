package com.intermond.port;

/** Microsoft refused to create or renew a change subscription, or could not be reached. */
public class SubscriptionException extends RuntimeException {

    public SubscriptionException(Throwable cause) {
        super("The change subscription was not accepted", cause);
    }
}
