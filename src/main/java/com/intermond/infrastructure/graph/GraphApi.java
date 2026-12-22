package com.intermond.infrastructure.graph;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Microsoft Graph over HTTP. Responses with an error status throw, so callers never read an error as data. */
@Component
class GraphApi {

    private final GraphTokens tokens;
    private final RestClient http;

    GraphApi(GraphTokens tokens, @Value("${intermond.graph.base-url}") String baseUrl) {
        this.tokens = tokens;
        var requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
        requests.setReadTimeout(Duration.ofSeconds(30));
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(requests).build();
    }

    RestClient as(String entraOid) {
        String token = tokens.accessToken(entraOid);
        return http.mutate().defaultHeaders(headers -> headers.setBearerAuth(token)).build();
    }

    /** For pre-authorised download links, which must not receive the user's token. */
    RestClient anonymous() {
        return http;
    }
}
