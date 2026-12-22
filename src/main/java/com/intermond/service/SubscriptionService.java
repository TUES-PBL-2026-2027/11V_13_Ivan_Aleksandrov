package com.intermond.service;

import com.intermond.domain.Subscription;
import com.intermond.domain.User;
import com.intermond.domain.WatchHandle;
import com.intermond.port.NotSignedInException;
import com.intermond.port.SubscriptionClient;
import com.intermond.port.SubscriptionException;
import com.intermond.repository.SubscriptionRepository;
import com.intermond.repository.UserRepository;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Keeps Microsoft notifying us about each user's mail and files. */
@Service
public class SubscriptionService {

    /** What we watch, and which kind of change matters. */
    static final Map<String, String> WATCHED = Map.of(
            "me/mailFolders('inbox')/messages", "created",
            "me/mailFolders('sentitems')/messages", "created",
            "me/drive/root", "updated");
    /** Microsoft allows just under 3 days for mail. */
    private static final Duration LIFETIME = Duration.ofDays(2);
    private static final Duration RENEW_BEFORE = Duration.ofHours(12);
    private static final Logger log = LoggerFactory.getLogger(SubscriptionService.class);

    private final SubscriptionClient client;
    private final SubscriptionRepository subscriptions;
    private final UserRepository users;

    SubscriptionService(SubscriptionClient client, SubscriptionRepository subscriptions,
            UserRepository users) {
        this.client = client;
        this.subscriptions = subscriptions;
        this.users = users;
    }

    /** Replaces the user's subscriptions, as the old ones may point to an address we no longer have. */
    @Async
    public void watch(String entraOid) {
        if (!client.isAvailable()) {
            log.info("No notification address is set, so changes are only read at sign-in and every few hours");
            return;
        }
        User user = users.findByEntraOid(entraOid).orElseThrow();
        subscriptions.deleteByUserEntraOid(entraOid);
        WATCHED.forEach((resource, changeType) -> {
            try {
                WatchHandle handle = client.create(entraOid, resource, changeType, OffsetDateTime.now().plus(LIFETIME));
                subscriptions.save(new Subscription(handle.id(), user, resource, handle.expiresAt()));
            } catch (SubscriptionException e) {
                log.warn("Changes of {} will not be reported", resource, e);
            }
        });
    }

    /** A failed renewal is tried again every hour until the subscription has expired. */
    @Scheduled(initialDelay = 1, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    void renewExpiring() {
        OffsetDateTime now = OffsetDateTime.now();
        for (Subscription subscription : subscriptions.findByExpiresAtBefore(now.plus(RENEW_BEFORE))) {
            try {
                WatchHandle handle = client.renew(subscription.getUser().getEntraOid(), subscription.getId(),
                        now.plus(LIFETIME));
                subscription.renewUntil(handle.expiresAt());
                subscriptions.save(subscription);
            } catch (SubscriptionException | NotSignedInException e) {
                log.warn("Subscription {} was not renewed", subscription.getId(), e);
                if (subscription.getExpiresAt().isBefore(now)) {
                    subscriptions.delete(subscription); // a new one is created at the next sign-in
                }
            }
        }
    }
}
