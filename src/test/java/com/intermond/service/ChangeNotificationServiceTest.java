package com.intermond.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.intermond.domain.Subscription;
import com.intermond.domain.User;
import com.intermond.repository.SubscriptionRepository;
import com.intermond.repository.UserRepository;
import com.intermond.service.ChangeNotificationService.Change;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;

class ChangeNotificationServiceTest {

    private final SubscriptionRepository subscriptions = mock(SubscriptionRepository.class);
    private final SyncCoordinator syncs = mock(SyncCoordinator.class);
    private final TaskScheduler scheduler = mock(TaskScheduler.class);
    private final ChangeNotificationService service = service("secret");

    @BeforeEach
    void subscriptions() {
        store("inbox", "me/mailFolders('inbox')/messages");
        store("sent", "me/mailFolders('sentitems')/messages");
        store("drive", "me/drive/root");
    }

    @Test
    void burst_causesOneSyncPerType_andLaterChangesSyncAgain() {
        service.changed(List.of(change("inbox"), change("sent"), change("inbox"), change("drive")));
        ArgumentCaptor<Runnable> scheduled = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler, times(2)).schedule(scheduled.capture(), any(Instant.class));
        verifyNoInteractions(syncs);

        scheduled.getAllValues().forEach(Runnable::run);
        verify(syncs).requestMailSync("oid", 10);
        verify(syncs).requestFileSync("oid");

        service.changed(List.of(change("inbox")));
        verify(scheduler, times(3)).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    void forgedOrUnknownChanges_areIgnored() {
        service.changed(List.of(new Change("inbox", "guess"), new Change("inbox", null), new Change(null, "secret"),
                change("unknown")));
        service("").changed(List.of(new Change("inbox", "")));

        verify(scheduler, never()).schedule(any(Runnable.class), any(Instant.class));
    }

    private ChangeNotificationService service(String clientState) {
        return new ChangeNotificationService(subscriptions, mock(UserRepository.class), syncs, scheduler, clientState);
    }

    private void store(String id, String resource) {
        when(subscriptions.findById(id)).thenReturn(Optional.of(
                new Subscription(id, new User("oid", "Ivan"), resource, OffsetDateTime.now())));
    }

    private static Change change(String subscriptionId) {
        return new Change(subscriptionId, "secret");
    }
}
