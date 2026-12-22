package com.intermond.infrastructure.graph;

import com.intermond.domain.WatchHandle;
import com.intermond.port.SubscriptionClient;
import com.intermond.port.SubscriptionException;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class GraphSubscriptionClient implements SubscriptionClient {

    record Subscription(String id, OffsetDateTime expirationDateTime) {

        WatchHandle toHandle() {
            return new WatchHandle(id, expirationDateTime);
        }
    }

    private final GraphApi graph;
    private final NotificationAddress address;
    private final String clientState;

    GraphSubscriptionClient(GraphApi graph, NotificationAddress address,
            @Value("${intermond.graph.client-state}") String clientState) {
        this.graph = graph;
        this.address = address;
        this.clientState = clientState;
    }

    @Override
    public boolean isAvailable() {
        return address.isConfigured() && StringUtils.hasText(clientState);
    }

    @Override
    public WatchHandle create(String entraOid, String resource, String changeType, OffsetDateTime expiresAt) {
        return send(() -> graph.as(entraOid).post().uri("/subscriptions").body(Map.of(
                "changeType", changeType,
                "notificationUrl", address.current(),
                "resource", resource,
                "expirationDateTime", expiresAt.toInstant().toString(),
                "clientState", clientState)));
    }

    @Override
    public WatchHandle renew(String entraOid, String subscriptionId, OffsetDateTime expiresAt) {
        return send(() -> graph.as(entraOid).patch().uri("/subscriptions/{id}", subscriptionId)
                .body(Map.of("expirationDateTime", expiresAt.toInstant().toString())));
    }

    private static WatchHandle send(Supplier<RestClient.RequestHeadersSpec<?>> request) {
        try {
            return request.get().retrieve().body(Subscription.class).toHandle();
        } catch (RestClientException e) {
            throw new SubscriptionException(e);
        }
    }
}
