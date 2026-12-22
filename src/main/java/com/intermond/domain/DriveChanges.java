package com.intermond.domain;

import java.util.List;

/** Files changed since the last sync, and the link that continues from here next time. */
public record DriveChanges(List<DriveItem> items, String deltaLink) {
}
