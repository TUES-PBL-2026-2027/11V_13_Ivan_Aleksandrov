package com.intermond.infrastructure.graph;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * The public address Microsoft calls. A server with a domain has a fixed one. A Cloudflare quick tunnel gets
 * a new one at every start, so there we ask the tunnel itself.
 */
@Component
class NotificationAddress {

    private static final String PATH = "/graph/notifications";

    private final String fixedUrl;
    private final String tunnelInfoUrl;

    NotificationAddress(@Value("${intermond.graph.notification-url}") String fixedUrl,
            @Value("${intermond.graph.tunnel-info-url}") String tunnelInfoUrl) {
        this.fixedUrl = fixedUrl;
        this.tunnelInfoUrl = tunnelInfoUrl;
    }

    boolean isConfigured() {
        return StringUtils.hasText(fixedUrl) || StringUtils.hasText(tunnelInfoUrl);
    }

    String current() {
        if (!StringUtils.hasText(tunnelInfoUrl)) {
            return fixedUrl;
        }
        String info = RestClient.create().get().uri(tunnelInfoUrl).retrieve().body(String.class);
        return "https://" + JsonMapper.shared().readTree(info).path("hostname").asString() + PATH;
    }
}
