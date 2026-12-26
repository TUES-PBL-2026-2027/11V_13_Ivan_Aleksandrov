package com.intermond.infrastructure.graph;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.intermond.domain.DriveChanges;
import com.intermond.domain.DriveItem;
import com.intermond.domain.MailMessage;
import com.intermond.domain.WatchHandle;
import com.intermond.infrastructure.FakeHttpServer;
import com.intermond.port.FileUnavailableException;
import com.intermond.port.MailNotSentException;
import com.intermond.port.NotSignedInException;
import com.intermond.port.SubscriptionException;
import java.io.IOException;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.client.HttpClientErrorException;
import tools.jackson.databind.json.JsonMapper;

class GraphClientsTest {

    private static final OffsetDateTime EXPIRY = OffsetDateTime.parse("2026-12-24T10:00:00Z");

    private FakeHttpServer server;
    private GraphApi graph;

    @BeforeEach
    void start() throws IOException {
        server = new FakeHttpServer();
        GraphTokens tokens = mock(GraphTokens.class);
        when(tokens.accessToken("oid")).thenReturn("secret");
        graph = new GraphApi(tokens, server.url());
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void inbox_asksForPlainTextAndFillsInMissingFields() {
        server.willReturn(200, """
                {"value":[{"id":"1","subject":null,"conversationId":"c","receivedDateTime":"2026-12-22T08:00:00Z",
                 "body":{"contentType":"text","content":"hello"}}]}""");

        MailMessage mail = new GraphMailClient(graph).inbox("oid", 10).get(0);

        assertThat(mail.text().subject()).isEqualTo("(no subject)");
        assertThat(mail.text().body()).isEqualTo("hello");
        assertThat(mail.time()).isEqualTo("2026-12-22T08:00:00Z");
        var request = server.requests.get(0);
        assertThat(request.uri()).startsWith("/me/mailFolders/inbox/messages?").endsWith("$top=10");
        assertThat(request.authorization()).isEqualTo("Bearer secret");
        assertThat(request.prefer()).isEqualTo("outlook.body-content-type=\"text\"");
    }

    @Test
    void replies_filterByEncodedConversationAndSortOldestFirst() {
        server.willReturn(200, """
                {"value":[{"id":"late","sentDateTime":"2026-12-22T09:00:00Z"},
                          {"id":"early","sentDateTime":"2026-12-22T08:00:00Z"}]}""");

        assertThat(new GraphMailClient(graph).replies("oid", "a+b=")).extracting(MailMessage::id)
                .containsExactly("early", "late");
        assertThat(server.requests.get(0).uri()).contains("conversationId%20eq%20'a%2Bb%3D'");
    }

    @Test
    void errorStatus_isNotReadAsAnEmptyMailbox() {
        server.willReturn(403, "{\"error\":{\"code\":\"ErrorAccessDenied\"}}");

        assertThatThrownBy(() -> new GraphMailClient(graph).inbox("oid", 10))
                .isInstanceOf(HttpClientErrorException.Forbidden.class);
    }

    @Test
    void driveChanges_followPagesAndSkipFolders() {
        server.willReturn(200, """
                {"value":[{"id":"folder","name":"Docs","folder":{}},{"id":"f","name":"a.pdf","size":5,"file":{}}],
                 "@odata.nextLink":"%s/next?token=a%%20b"}""".formatted(server.url()));
        server.willReturn(200, "{\"value\":[{\"id\":\"gone\",\"deleted\":{}}],\"@odata.deltaLink\":\"delta-2\"}");

        DriveChanges changes = new GraphDriveClient(graph).changes("oid", null);

        assertThat(changes.items()).containsExactly(new DriveItem("f", "a.pdf", null, 5, null, false),
                new DriveItem("gone", null, null, 0, null, true));
        assertThat(changes.deltaLink()).isEqualTo("delta-2");
        assertThat(server.requests.get(1).uri()).isEqualTo("/next?token=a%20b");
    }

    @Test
    void driveChanges_startOverWhenTheSavedLinkExpired() {
        server.willReturn(410, "{}");
        server.willReturn(200, "{\"value\":[],\"@odata.deltaLink\":\"fresh\"}");

        assertThat(new GraphDriveClient(graph).changes("oid", server.url() + "/old").deltaLink()).isEqualTo("fresh");
        assertThat(server.requests.get(1).uri()).isEqualTo("/me/drive/root/delta");
    }

    @Test
    void driveContent_followsTheRedirectWithoutTheToken() {
        server.willRedirectTo(server.url() + "/download");
        server.willReturn(200, "bytes");

        assertThat(new GraphDriveClient(graph).content("oid", "f")).asString().isEqualTo("bytes");
        assertThat(server.requests.get(0).authorization()).isEqualTo("Bearer secret");
        assertThat(server.requests.get(1).authorization()).isNull();
    }

    @Test
    void failedDownload_concernsOnlyThatFile() {
        server.willReturn(404, "{}");

        assertThatThrownBy(() -> new GraphDriveClient(graph).content("oid", "f"))
                .isInstanceOf(FileUnavailableException.class);
    }

    @Test
    void subscription_usesTheTunnelsCurrentAddress_andRefusalsAreTranslated() {
        server.willReturn(200, "{\"hostname\":\"abc.trycloudflare.com\"}");
        server.willReturn(400, "{}");
        var client = new GraphSubscriptionClient(graph,
                new NotificationAddress("https://old.test/hook", server.url() + "/quicktunnel"), "state");

        assertThatThrownBy(() -> client.create("oid", "me/drive/root", "updated", EXPIRY))
                .isInstanceOf(SubscriptionException.class);
        assertThat(server.requests.get(1).body())
                .contains("\"notificationUrl\":\"https://abc.trycloudflare.com/graph/notifications\"");
    }

    @Test
    void unreachableTunnel_isARefusal_andMicrosoftIsNotAsked() throws IOException {
        FakeHttpServer stopped = new FakeHttpServer();
        stopped.close();
        var client = new GraphSubscriptionClient(graph, new NotificationAddress("", stopped.url()), "state");

        assertThatThrownBy(() -> client.create("oid", "me/drive/root", "updated", EXPIRY))
                .isInstanceOf(SubscriptionException.class);
        assertThat(server.requests).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"'', '', state, false", "https://a.test, '', ' ', false", "https://a.test, '', state, true",
            "'', http://tunnel, state, true"})
    void subscriptions_needAnAddressAndASecret(String fixedUrl, String tunnelUrl, String secret, boolean available) {
        assertThat(new GraphSubscriptionClient(graph, new NotificationAddress(fixedUrl, tunnelUrl), secret)
                .isAvailable()).isEqualTo(available);
    }

    @Test
    void subscriptions_areCreatedAndRenewed() {
        String confirmed = "{\"id\":\"s1\",\"expirationDateTime\":\"2026-12-24T10:00:00Z\"}";
        server.willReturn(201, confirmed);
        server.willReturn(200, confirmed);
        var client = new GraphSubscriptionClient(graph,
                new NotificationAddress("https://example.test/hook", ""), "state");

        assertThat(client.create("oid", "me/drive/root", "updated", EXPIRY)).isEqualTo(new WatchHandle("s1", EXPIRY));
        assertThat(client.renew("oid", "s1", EXPIRY)).isEqualTo(new WatchHandle("s1", EXPIRY));

        assertThat(server.requests.get(0).body()).contains("https://example.test/hook", "\"clientState\":\"state\"",
                "2026-12-24T10:00:00Z");
        assertThat(server.requests.get(1).method()).isEqualTo("PATCH");
        assertThat(server.requests.get(1).uri()).isEqualTo("/subscriptions/s1");
    }

    @Test
    void send_postsTheMessageAsText_andSavesItToSentItems() {
        server.willReturn(202, "");

        new GraphMailClient(graph).send("oid", "anna@example.test", "Load", "Hello");

        var request = server.requests.get(0);
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.uri()).isEqualTo("/me/sendMail");
        assertThat(request.authorization()).isEqualTo("Bearer secret");
        var json = JsonMapper.shared().readTree(request.body());
        assertThat(json.path("message").path("subject").asString()).isEqualTo("Load");
        assertThat(json.path("message").path("body").path("contentType").asString()).isEqualTo("Text");
        assertThat(json.path("message").path("body").path("content").asString()).isEqualTo("Hello");
        assertThat(json.path("message").path("toRecipients").get(0).path("emailAddress").path("address").asString())
                .isEqualTo("anna@example.test");
        assertThat(json.path("saveToSentItems").asBoolean()).isTrue();
    }

    @Test
    void send_withoutThePermission_asksToSignInAgain() {
        server.willReturn(403, "{\"error\":{\"code\":\"ErrorAccessDenied\"}}");

        assertThatThrownBy(() -> new GraphMailClient(graph).send("oid", "anna@example.test", "Load", "Hello"))
                .isInstanceOf(NotSignedInException.class);
    }

    @Test
    void send_otherFailures_areNotSent() {
        server.willReturn(500, "{}");

        assertThatThrownBy(() -> new GraphMailClient(graph).send("oid", "anna@example.test", "Load", "Hello"))
                .isInstanceOf(MailNotSentException.class);
    }
}
