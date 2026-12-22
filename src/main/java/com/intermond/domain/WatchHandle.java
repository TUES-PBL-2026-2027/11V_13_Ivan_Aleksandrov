package com.intermond.domain;

import java.time.OffsetDateTime;

/** A change subscription as Microsoft confirmed it. The expiry may be earlier than the one we asked for. */
public record WatchHandle(String id, OffsetDateTime expiresAt) {
}
