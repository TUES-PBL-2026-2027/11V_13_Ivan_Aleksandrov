package com.intermond.infrastructure.graph;

import com.intermond.domain.MailMessage;
import com.intermond.domain.MailText;
import com.intermond.port.MailClient;
import com.intermond.port.MailNotSentException;
import com.intermond.port.NotSignedInException;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

@Component
class GraphMailClient implements MailClient {

    private static final String RECEIVED = "$select=id,subject,conversationId,receivedDateTime,body";
    private static final String SENT = "$select=id,subject,conversationId,sentDateTime,body";

    record Page(List<Message> value) {
    }

    record Message(String id, String subject, String conversationId, OffsetDateTime receivedDateTime,
            OffsetDateTime sentDateTime, Body body) {

        MailMessage toMail() {
            return new MailMessage(id, conversationId, receivedDateTime == null ? sentDateTime : receivedDateTime,
                    new MailText(Objects.requireNonNullElse(subject, "(no subject)"),
                            body == null || body.content() == null ? "" : body.content()));
        }
    }

    record Body(String content) {
    }

    private final GraphApi graph;

    GraphMailClient(GraphApi graph) {
        this.graph = graph;
    }

    @Override
    public List<MailMessage> inbox(String entraOid, int limit) {
        return list(entraOid, "/me/mailFolders/inbox/messages?" + RECEIVED
                + "&$orderby=receivedDateTime desc&$top={limit}", limit);
    }

    @Override
    public List<MailMessage> sent(String entraOid, int limit) {
        return list(entraOid, "/me/mailFolders/sentitems/messages?" + SENT
                + "&$orderby=sentDateTime desc&$top={limit}", limit);
    }

    @Override
    public MailMessage message(String entraOid, String messageId) {
        return get(entraOid, Message.class, "/me/messages/{id}?" + RECEIVED, messageId).toMail();
    }

    /** Sorted here, because Graph rejects some combinations of filter and order. */
    @Override
    public List<MailMessage> replies(String entraOid, String conversationId) {
        return list(entraOid, "/me/mailFolders/sentitems/messages?" + SENT
                + "&$filter=conversationId eq '{id}'&$top=50", conversationId).stream()
                .sorted(Comparator.comparing(MailMessage::time)).toList();
    }

    @Override
    public void send(String entraOid, String to, String subject, String text) {
        try {
            graph.as(entraOid).post().uri("/me/sendMail").body(Map.of(
                    "message", Map.of(
                            "subject", subject,
                            "body", Map.of("contentType", "Text", "content", text),
                            "toRecipients", List.of(Map.of("emailAddress", Map.of("address", to)))),
                    "saveToSentItems", true))
                    .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.Forbidden e) {
            throw new NotSignedInException(e);
        } catch (RestClientException e) {
            throw new MailNotSentException(e);
        }
    }

    private List<MailMessage> list(String entraOid, String uri, Object variable) {
        return get(entraOid, Page.class, uri, variable).value().stream().map(Message::toMail).toList();
    }

    private <T> T get(String entraOid, Class<T> type, String uri, Object variable) {
        return graph.as(entraOid).get().uri(uri, variable)
                .header("Prefer", "outlook.body-content-type=\"text\"")
                .retrieve().body(type);
    }
}
