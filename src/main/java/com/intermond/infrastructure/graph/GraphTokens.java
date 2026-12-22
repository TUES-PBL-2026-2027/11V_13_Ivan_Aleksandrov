package com.intermond.infrastructure.graph;

import com.intermond.port.NotSignedInException;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.ClientAuthorizationException;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.stereotype.Component;

/** Gives a valid access token for a user, refreshing it when it has expired. Works without a web request. */
@Component
class GraphTokens {

    private final AuthorizedClientServiceOAuth2AuthorizedClientManager clients;

    GraphTokens(ClientRegistrationRepository registrations, OAuth2AuthorizedClientService stored) {
        clients = new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, stored);
        clients.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder().refreshToken().build());
    }

    String accessToken(String entraOid) {
        try {
            OAuth2AuthorizedClient client = clients.authorize(
                    OAuth2AuthorizeRequest.withClientRegistrationId("entra").principal(entraOid).build());
            if (client == null) {
                throw new NotSignedInException(null);
            }
            return client.getAccessToken().getTokenValue();
        } catch (ClientAuthorizationException e) {
            if (OAuth2ErrorCodes.INVALID_GRANT.equals(e.getError().getErrorCode())) {
                throw new NotSignedInException(e);
            }
            throw e; // Microsoft is unreachable or misconfigured: signing in again would not help
        }
    }
}
