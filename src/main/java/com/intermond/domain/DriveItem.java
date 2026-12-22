package com.intermond.domain;

import java.time.OffsetDateTime;

/** A new, changed or deleted OneDrive file. Deleted files may carry only an id. */
public record DriveItem(String id, String name, String webUrl, long size, OffsetDateTime modifiedAt, boolean deleted) {
}
