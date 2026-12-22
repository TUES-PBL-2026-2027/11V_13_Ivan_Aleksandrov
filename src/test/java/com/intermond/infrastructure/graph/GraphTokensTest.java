package com.intermond.infrastructure.graph;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.intermond.infrastructure.FakeHttpServer;
import com.intermond.port.NotSignedInException;
import java.io.IOException;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.client.ClientAuthorizationException;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;

class GraphTokensTest {

    private FakeHttpServer entra;
    private ClientRegistration registration;
    private InMemoryOAuth2AuthorizedClientService stored;
    private GraphTokens tokens;

    @BeforeEach
    void start() throws IOException {
        entra = new FakeHttpServer();
        registration = ClientRegistration.withRegistrationId("entra").clientId("id").clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE).redirectUri("http://localhost/back")
                .authorizationUri(entra.url() + "/authorize").tokenUri(entra.url() + "/token").build();
        var registrations = new InMemoryClientRegistrationRepository(registration);
        stored = new InMemoryOAuth2AuthorizedClientService(registrations);
        tokens = new GraphTokens(registrations, stored);
    }

    @AfterEach
    void stop() {
        entra.close();
    }

    @Test
    void validToken_isReused() {
        store(Instant.now().plusSeconds(3600));

        assertThat(tokens.accessToken("oid")).isEqualTo("old");
        assertThat(entra.requests).isEmpty();
    }

    @Test
    void expiredToken_isRefreshedAndStored() {
        store(Instant.now().minusSeconds(60));
        entra.willReturn(200, "{\"access_token\":\"new\",\"token_type\":\"Bearer\",\"expires_in\":3600}");

        assertThat(tokens.accessToken("oid")).isEqualTo("new");
        assertThat(tokens.accessToken("oid")).isEqualTo("new");
        assertThat(entra.requests).hasSize(1);
    }

    @Test
    void unknownUserOrRevokedToken_mustSignInAgain() {
        assertThatThrownBy(() -> tokens.accessToken("stranger")).isInstanceOf(NotSignedInException.class);

        store(Instant.now().minusSeconds(60));
        entra.willReturn(400, "{\"error\":\"invalid_grant\"}");
        assertThatThrownBy(() -> tokens.accessToken("oid")).isInstanceOf(NotSignedInException.class);
    }

    @Test
    void brokenConfiguration_isNotReportedAsSignedOut() {
        store(Instant.now().minusSeconds(60));
        entra.willReturn(401, "{\"error\":\"invalid_client\"}");

        assertThatThrownBy(() -> tokens.accessToken("oid")).isInstanceOf(ClientAuthorizationException.class);
    }

    private void store(Instant expiresAt) {
        Instant issuedAt = expiresAt.minusSeconds(3600);
        stored.saveAuthorizedClient(new OAuth2AuthorizedClient(registration, "oid",
                new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "old", issuedAt, expiresAt),
                new OAuth2RefreshToken("refresh", issuedAt)), new TestingAuthenticationToken("oid", null));
    }
}
