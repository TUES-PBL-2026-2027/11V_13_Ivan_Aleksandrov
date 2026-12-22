package com.intermond.infrastructure.graph;

import com.intermond.domain.WatchHandle;
import com.intermond.port.SubscriptionClient;
import java.time.OffsetDateTime;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class GraphSubscriptionClient implements SubscriptionClient {

    record Subscription(String id, OffsetDateTime expirationDateTime) {

        WatchHandle toHandle() {
            return new WatchHandle(id, expirationDateTime);
        }
    }

    private final GraphApi graph;
    private final String notificationUrl;
    private final String clientState;

    GraphSubscriptionClient(GraphApi graph, @Value("${intermond.graph.notification-url}") String notificationUrl,
            @Value("${intermond.graph.client-state}") String clientState) {
        this.graph = graph;
        this.notificationUrl = notificationUrl;
        this.clientState = clientState;
    }

    @Override
    public WatchHandle create(String entraOid, String resource, String changeType, OffsetDateTime expiresAt) {
        return graph.as(entraOid).post().uri("/subscriptions").body(Map.of(
                "changeType", changeType,
                "notificationUrl", notificationUrl,
                "resource", resource,
                "expirationDateTime", expiresAt.toInstant().toString(),
                "clientState", clientState)).retrieve().body(Subscription.class).toHandle();
    }

    @Override
    public WatchHandle renew(String entraOid, String subscriptionId, OffsetDateTime expiresAt) {
        return graph.as(entraOid).patch().uri("/subscriptions/{id}", subscriptionId)
                .body(Map.of("expirationDateTime", expiresAt.toInstant().toString()))
                .retrieve().body(Subscription.class).toHandle();
    }
}
