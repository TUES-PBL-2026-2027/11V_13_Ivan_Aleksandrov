package com.intermond.port;

/** We hold no valid Microsoft token for this user, so they must sign in again. */
public class NotSignedInException extends RuntimeException {

    public NotSignedInException(Throwable cause) {
        super("No valid Microsoft token for this user", cause);
    }
}
