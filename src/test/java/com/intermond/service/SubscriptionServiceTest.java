package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.domain.Subscription;
import com.intermond.domain.User;
import com.intermond.domain.WatchHandle;
import com.intermond.port.SubscriptionClient;
import com.intermond.port.SubscriptionException;
import com.intermond.repository.SubscriptionRepository;
import com.intermond.repository.UserRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SubscriptionServiceTest {

    private static final User IVAN = new User("oid", "Ivan");

    private final SubscriptionClient client = mock(SubscriptionClient.class);
    private final SubscriptionRepository subscriptions = mock(SubscriptionRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final SubscriptionService service = new SubscriptionService(client, subscriptions, users);

    @Test
    void watch_replacesAllSubscriptions_andOneRefusalDoesNotStopTheOthers() {
        when(client.isAvailable()).thenReturn(true);
        when(users.findByEntraOid("oid")).thenReturn(Optional.of(IVAN));
        when(client.create(any(), any(), any(), any())).thenReturn(new WatchHandle("s", OffsetDateTime.now()));
        when(client.create(any(), eq("me/drive/root"), any(), any())).thenThrow(new SubscriptionException(null));

        service.watch("oid");

        verify(subscriptions).deleteByUserEntraOid("oid");
        verify(subscriptions, times(2)).save(argThat(s -> s.getResource().contains("messages")));
        verify(subscriptions, times(2)).save(any());
    }

    @Test
    void watch_withoutAPublicAddress_doesNothing() {
        service.watch("oid");

        verify(client, never()).create(any(), any(), any(), any());
        verify(subscriptions, never()).deleteByUserEntraOid(any());
    }

    @Test
    void renewal_isRetriedUntilTheSubscriptionHasExpired() {
        OffsetDateTime now = OffsetDateTime.now();
        Subscription renewed = subscription("renewed", now.plusHours(1));
        Subscription failing = subscription("failing", now.plusHours(1));
        Subscription expired = subscription("expired", now.minusHours(1));
        when(subscriptions.findByExpiresAtBefore(any())).thenReturn(List.of(failing, expired, renewed));
        when(client.renew(any(), any(), any())).thenThrow(new SubscriptionException(null));
        OffsetDateTime later = now.plusDays(2);
        doReturn(new WatchHandle("renewed", later)).when(client).renew(any(), eq("renewed"), any());

        service.renewExpiring();

        assertThat(renewed.getExpiresAt()).isEqualTo(later);
        verify(subscriptions).save(renewed);
        verify(subscriptions).delete(expired);
        verify(subscriptions, never()).delete(failing);
    }

    private static Subscription subscription(String id, OffsetDateTime expiresAt) {
        return new Subscription(id, IVAN, "me/drive/root", expiresAt);
    }
}
