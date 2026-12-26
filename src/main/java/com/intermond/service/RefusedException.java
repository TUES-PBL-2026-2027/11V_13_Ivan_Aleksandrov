package com.intermond.service;

/** A change the app will not make. The message is shown to the user as it is. */
public class RefusedException extends RuntimeException {

    public RefusedException(String message) {
        super(message);
    }
}
