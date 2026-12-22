package com.intermond.service;

import com.intermond.domain.Subscription;
import com.intermond.repository.SubscriptionRepository;
import com.intermond.repository.UserRepository;
import com.intermond.service.SyncCoordinator.Type;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Turns change notifications from Microsoft into syncs. */
@Service
public class ChangeNotificationService {

    /** One change, as Microsoft reports it. It says what changed, not how, so we sync to find out. */
    public record Change(String subscriptionId, String clientState) {
    }

    private record Pending(Type type, String entraOid) {
    }

    private static final int NEWEST_EMAILS = 10;
    /** One action often causes a burst of notifications. */
    private static final Duration DEBOUNCE = Duration.ofSeconds(7);

    private final SubscriptionRepository subscriptions;
    private final UserRepository users;
    private final SyncCoordinator syncs;
    private final TaskScheduler scheduler;
    private final String clientState;
    private final Set<Pending> pending = ConcurrentHashMap.newKeySet();

    ChangeNotificationService(SubscriptionRepository subscriptions, UserRepository users, SyncCoordinator syncs,
            TaskScheduler scheduler, @Value("${intermond.graph.client-state}") String clientState) {
        this.subscriptions = subscriptions;
        this.users = users;
        this.syncs = syncs;
        this.scheduler = scheduler;
        this.clientState = clientState;
    }

    /** Anyone can call our public address, so changes without the secret we gave Microsoft are ignored. */
    public void changed(List<Change> changes) {
        changes.stream().filter(this::isGenuine)
                .flatMap(change -> subscriptions.findById(change.subscriptionId()).stream())
                .map(ChangeNotificationService::whatToSync)
                .filter(pending::add)
                .forEach(what -> scheduler.schedule(() -> {
                    pending.remove(what);
                    sync(what);
                }, Instant.now().plus(DEBOUNCE)));
    }

    /** Safety net for notifications that got lost. */
    @Scheduled(initialDelay = 6, fixedDelay = 6, timeUnit = TimeUnit.HOURS)
    void syncEveryone() {
        users.findAll().forEach(user -> {
            sync(new Pending(Type.MAIL, user.getEntraOid()));
            sync(new Pending(Type.FILES, user.getEntraOid()));
        });
    }

    private void sync(Pending what) {
        switch (what.type()) {
            case MAIL -> syncs.requestMailSync(what.entraOid(), NEWEST_EMAILS);
            case FILES -> syncs.requestFileSync(what.entraOid());
        }
    }

    private boolean isGenuine(Change change) {
        return StringUtils.hasText(clientState) && change.subscriptionId() != null && change.clientState() != null
                && MessageDigest.isEqual(clientState.getBytes(StandardCharsets.UTF_8),
                        change.clientState().getBytes(StandardCharsets.UTF_8));
    }

    private static Pending whatToSync(Subscription subscription) {
        return new Pending(subscription.getResource().contains("messages") ? Type.MAIL : Type.FILES,
                subscription.getUser().getEntraOid());
    }
}
