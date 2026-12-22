package com.intermond.port;

import com.intermond.domain.WatchHandle;
import java.time.OffsetDateTime;

/** Asks Microsoft to notify us of changes. Methods throw {@link NotSignedInException} if the user must sign in again. */
public interface SubscriptionClient {

    WatchHandle create(String entraOid, String resource, String changeType, OffsetDateTime expiresAt);

    WatchHandle renew(String entraOid, String subscriptionId, OffsetDateTime expiresAt);
}
