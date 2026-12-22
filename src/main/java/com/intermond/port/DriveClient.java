package com.intermond.port;

import com.intermond.domain.DriveChanges;

/** Reads a user's OneDrive. Methods throw {@link NotSignedInException} if the user must sign in again. */
public interface DriveClient {

    /** Changes since the given delta link, or every file if it is null. */
    DriveChanges changes(String entraOid, String deltaLink);

    /** Throws {@link FileUnavailableException} if this file cannot be downloaded. */
    byte[] content(String entraOid, String itemId);
}
