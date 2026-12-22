package com.intermond.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.intermond.domain.FileSummary;
import com.intermond.domain.InvoiceData;
import com.intermond.domain.LoadData;
import com.intermond.domain.MailContext;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailRank;
import com.intermond.domain.MailText;
import com.intermond.infrastructure.FakeHttpServer;
import com.intermond.port.AiException;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ClaudeAnalyzerTest {

    private static final MailText MAIL = new MailText("Invoice 42", "Please pay 100.50 EUR");
    private static final MailContext CONTEXT = new MailContext("Intermond", List.of("Acme", "Globex"));

    private FakeHttpServer server;
    private ClaudeAnalyzer analyzer;

    @BeforeEach
    void start() throws IOException {
        server = new FakeHttpServer();
        analyzer = new ClaudeAnalyzer(AnthropicOkHttpClient.builder()
                .apiKey("test").baseUrl(server.url()).maxRetries(0).build(), "test-model");
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void classify_sendsMailAndContextAndReadsTheKind() {
        claudeSays("{\"kind\":\"INVOICE\"}");

        assertThat(analyzer.classify(MAIL, CONTEXT)).isEqualTo(MailKind.INVOICE);

        JsonNode request = sentRequest();
        assertThat(request.path("model").asString()).isEqualTo("test-model");
        assertThat(request.path("output_config").path("effort").asString()).isEqualTo("low");
        assertThat(request.path("output_config").path("format").path("type").asString()).isEqualTo("json_schema");
        assertThat(request.path("messages").toString())
                .contains("Our company: Intermond", "Acme, Globex", "Invoice 42", "100.50 EUR");
    }

    @Test
    void extractInvoice_turnsUnsureFieldsIntoNull() {
        claudeSays("{\"company\":null,\"amount\":100.50}");

        assertThat(analyzer.extractInvoice(MAIL, CONTEXT)).isEqualTo(new InvoiceData(null, new BigDecimal("100.50")));
    }

    @Test
    void extractLoad_readsAllFields() {
        claudeSays("{\"company\":\"Acme\",\"origin\":\"Sofia\",\"destination\":\"Berlin\",\"weightKg\":1200}");

        assertThat(analyzer.extractLoad(MAIL, CONTEXT))
                .isEqualTo(new LoadData("Acme", "Sofia", "Berlin", new BigDecimal("1200")));
    }

    @Test
    void rank_returnsZeroBasedIndexesAndDropsEmailsThatDoNotExist() {
        claudeSays("""
                {"ranking":[{"number":2,"rank":1,"reason":"due today"},{"number":9,"rank":2,"reason":"made up"},
                            {"number":1,"rank":0,"reason":"no such rank"}]}""");

        assertThat(analyzer.rank(List.of(MAIL, MAIL))).containsExactly(new MailRank(1, 1, "due today"));
    }

    @Test
    void findReply_returnsZeroBasedIndexOrEmpty() {
        claudeSays("{\"number\":2}");
        claudeSays("{\"number\":null}");
        claudeSays("{\"number\":3}");

        assertThat(analyzer.findReply(MAIL, List.of(MAIL, MAIL))).hasValue(1);
        assertThat(analyzer.findReply(MAIL, List.of(MAIL, MAIL))).isEmpty();
        assertThat(analyzer.findReply(MAIL, List.of(MAIL, MAIL))).isEmpty();
    }

    @Test
    void summarizeFile_sendsPdfAsDocumentAndOtherFilesAsText() {
        claudeSays("{\"type\":\"contract\",\"summary\":\"A deal.\"}");
        claudeSays("{\"type\":\"other\",\"summary\":\"Notes.\"}");

        assertThat(analyzer.summarizeFile("A.PDF", "x".getBytes())).isEqualTo(new FileSummary("contract", "A deal."));
        assertThat(sentRequest().path("messages").toString()).contains("application/pdf", "File name: A.PDF");

        analyzer.summarizeFile("notes.txt", "call Acme".getBytes());
        assertThat(sentRequest().path("messages").toString()).contains("call Acme").doesNotContain("application/pdf");
    }

    @Test
    void draftReply_returnsPlainText() {
        claudeSays("Dear Acme");

        assertThat(analyzer.draftReply(MAIL, null)).isEqualTo("Dear Acme");
        assertThat(sentRequest().path("messages").toString()).contains("on behalf of our company");
    }

    @Test
    void refusedCutOffOrMalformedReplies_areErrors() {
        claudeSays("refusal", "{\"kind\":\"LOAD\"}");
        claudeSays("max_tokens", "half a sen");
        claudeSays("not json");

        assertThatThrownBy(() -> analyzer.classify(MAIL, CONTEXT)).isInstanceOf(AiException.class);
        assertThatThrownBy(() -> analyzer.chat("hi")).isInstanceOf(AiException.class);
        assertThatThrownBy(() -> analyzer.classify(MAIL, CONTEXT)).isInstanceOf(AiException.class);
    }

    @Test
    void httpErrors_areTranslated() {
        server.willReturn(401, "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"no\"}}");

        assertThatThrownBy(() -> analyzer.chat("hi")).isInstanceOf(AiException.class);
    }

    private void claudeSays(String text) {
        claudeSays("end_turn", text);
    }

    private void claudeSays(String stopReason, String text) {
        var mapper = JsonMapper.shared();
        server.willReturn(200, """
                {"id":"msg_1","type":"message","role":"assistant","model":"test-model","stop_sequence":null,
                 "stop_reason":"%s","content":[{"type":"text","text":%s,"citations":null}],
                 "usage":{"input_tokens":1,"output_tokens":1}}""".formatted(stopReason, mapper.writeValueAsString(text)));
    }

    private JsonNode sentRequest() {
        return JsonMapper.shared().readTree(server.requests.get(server.requests.size() - 1).body());
    }
}
