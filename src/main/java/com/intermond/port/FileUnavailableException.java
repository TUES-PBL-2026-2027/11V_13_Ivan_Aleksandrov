package com.intermond.port;

/** One file could not be downloaded. Others may still work. */
public class FileUnavailableException extends RuntimeException {

    public FileUnavailableException(Throwable cause) {
        super("The file could not be downloaded", cause);
    }
}
