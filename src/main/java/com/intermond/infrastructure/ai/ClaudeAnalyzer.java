package com.intermond.infrastructure.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.messages.Base64PdfSource;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.DocumentBlockParam;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredOutputConfig;
import com.anthropic.models.messages.TextBlockParam;
import com.intermond.domain.FileSummary;
import com.intermond.domain.InvoiceData;
import com.intermond.domain.LoadData;
import com.intermond.domain.MailContext;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailRank;
import com.intermond.domain.MailText;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Adapts the Claude API to {@link AiAnalyzer}. The nested records are the JSON shapes Claude must answer in. */
@Component
public class ClaudeAnalyzer implements AiAnalyzer {

    /** Includes the model's own thinking, so it is far above the length of the answers. */
    private static final long MAX_TOKENS = 8192;
    /** How much of each text is sent, in characters. Enough to understand it, and long ones cost more. */
    private static final int RANKED_BODY = 1500;
    private static final int RECEIVED_BODY = 1000;
    private static final int SENT_BODY = 300;
    private static final int DRAFTED_BODY = 3000;
    private static final int FILE_TEXT = 20_000;

    record KindAnswer(MailKind kind) {
    }

    record InvoiceAnswer(Optional<String> company, Optional<BigDecimal> amount) {
    }

    record LoadAnswer(Optional<String> company, Optional<String> origin, Optional<String> destination,
            Optional<BigDecimal> weightKg) {
    }

    record RankAnswer(List<RankedMail> ranking) {
    }

    record RankedMail(int number, int rank, String reason) {
    }

    record ReplyAnswer(Optional<Integer> number) {
    }

    private final AnthropicClient claude;
    private final String model;

    public ClaudeAnalyzer(AnthropicClient claude, @Value("${intermond.ai.model}") String model) {
        this.claude = claude;
        this.model = model;
    }

    @Override
    public MailKind classify(MailText mail, MailContext context) {
        return ask(KindAnswer.class, aboutMail("Classify the email as an invoice, a freight load, or unrelated.",
                mail, context)).kind();
    }

    @Override
    public InvoiceData extractInvoice(MailText mail, MailContext context) {
        InvoiceAnswer answer = ask(InvoiceAnswer.class, aboutMail(
                "Give the company and amount of the invoice in the email. Use null if unsure.", mail, context));
        return new InvoiceData(answer.company().orElse(null), answer.amount().orElse(null));
    }

    @Override
    public LoadData extractLoad(MailText mail, MailContext context) {
        LoadAnswer answer = ask(LoadAnswer.class, aboutMail(
                "Give the company, origin, destination and weight in kg of the freight load in the email. "
                        + "Use null if unsure.", mail, context));
        return new LoadData(answer.company().orElse(null), answer.origin().orElse(null),
                answer.destination().orElse(null), answer.weightKg().orElse(null));
    }

    @Override
    public List<MailRank> rank(List<MailText> mails) {
        String prompt = """
                Rank these unanswered emails against each other by how urgently the freight forwarder should reply. \
                Rank 1 is most urgent. Leave out emails that have nothing to do with transport, logistics, business \
                or expenses. Give a one-line reason for each.

                """ + numbered(mails, RANKED_BODY);
        return ask(RankAnswer.class, prompt).ranking().stream()
                .filter(r -> isNumberOf(r.number(), mails) && r.rank() >= 1)
                .map(r -> new MailRank(r.number() - 1, r.rank(), r.reason()))
                .toList();
    }

    @Override
    public OptionalInt findReply(MailText received, List<MailText> sent) {
        String prompt = """
                Received email:
                %s

                Which of our sent emails below handles this same request? Answer null if none does.

                %s""".formatted(format(received, RECEIVED_BODY), numbered(sent, SENT_BODY));
        return ask(ReplyAnswer.class, prompt).number().stream()
                .filter(n -> isNumberOf(n, sent))
                .mapToInt(n -> n - 1)
                .findFirst();
    }

    @Override
    public String draftReply(MailText mail, String ourCompany) {
        return chat("""
                Our company received the email below. Write our short, polite reply on behalf of %s. \
                What the sender asks for is for us to do: say how we respond to it, and never \
                make the same requests back to them. If the email was forwarded, reply to its original sender. \
                Do not invent facts or agree to a price or date; put at most three [square brackets] where we must decide. \
                Use the language of the email. Plain text, no subject line, sign off with the company name. \
                Return only the email itself, without notes or explanations.

                %s""".formatted(Objects.requireNonNullElse(ourCompany, "our company"), format(mail, DRAFTED_BODY)));
    }

    @Override
    public FileSummary summarizeFile(String name, byte[] content) {
        String prompt = "Classify this OneDrive file (invoice, load, contract, report, other) "
                + "and summarise it in 1-2 sentences.\n\nFile name: " + name;
        if (name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            return ask(FileSummary.class, List.of(pdf(content), text(prompt)));
        }
        String text = new String(content, StandardCharsets.UTF_8);
        return ask(FileSummary.class, prompt + "\n\n" + text.substring(0, Math.min(text.length(), FILE_TEXT)));
    }

    @Override
    public String chat(String prompt) {
        try {
            var reply = claude.messages().create(MessageCreateParams.builder()
                    .model(model).maxTokens(MAX_TOKENS).addUserMessage(prompt).build());
            requireFinished(reply.stopReason());
            return reply.content().stream().map(ContentBlock::text).flatMap(Optional::stream)
                    .map(block -> block.text()).collect(Collectors.joining());
        } catch (AnthropicException e) {
            throw new AiException("Claude request failed", e);
        }
    }

    private <T> T ask(Class<T> answerType, String prompt) {
        return ask(answerType, List.of(text(prompt)));
    }

    /** Low effort: these are short reading tasks, and thinking is billed. */
    private <T> T ask(Class<T> answerType, List<ContentBlockParam> content) {
        try {
            var reply = claude.messages().create(MessageCreateParams.builder()
                    .model(model)
                    .maxTokens(MAX_TOKENS)
                    .outputConfig(StructuredOutputConfig.<T>builder()
                            .format(answerType).effort(OutputConfig.Effort.LOW).build())
                    .addUserMessageOfContentBlockParams(content)
                    .build());
            requireFinished(reply.stopReason());
            return reply.content().stream().flatMap(block -> block.text().stream())
                    .reduce((earlier, last) -> last)
                    .orElseThrow(() -> new AiException("Claude sent no answer"))
                    .text();
        } catch (AnthropicException e) {
            throw new AiException("Claude request failed", e);
        }
    }

    /** A refused or cut-off reply can still hold text, so it must not be read as an answer. */
    private static void requireFinished(Optional<StopReason> reason) {
        if (!reason.equals(Optional.of(StopReason.END_TURN))) {
            throw new AiException("Claude stopped early: " + reason.map(StopReason::toString).orElse("unknown"));
        }
    }

    private static String aboutMail(String task, MailText mail, MailContext context) {
        return """
                %s

                Our company: %s. The company in the email is the other party, never us.
                Known companies: %s
                If the email is from a known company, use its exact name.

                %s""".formatted(task, Objects.requireNonNullElse(context.ourCompany(), "unknown"),
                String.join(", ", context.knownCompanies()), format(mail, Integer.MAX_VALUE));
    }

    /** Numbers from 1, as models count more reliably that way. */
    private static String numbered(List<MailText> mails, int bodyLimit) {
        return IntStream.range(0, mails.size())
                .mapToObj(i -> "[" + (i + 1) + "] " + format(mails.get(i), bodyLimit))
                .collect(Collectors.joining("\n\n"));
    }

    private static boolean isNumberOf(int number, List<MailText> mails) {
        return number >= 1 && number <= mails.size();
    }

    private static String format(MailText mail, int bodyLimit) {
        return "Subject: " + mail.subject() + "\n" + mail.bodyStart(bodyLimit);
    }

    private static ContentBlockParam text(String text) {
        return ContentBlockParam.ofText(TextBlockParam.builder().text(text).build());
    }

    private static ContentBlockParam pdf(byte[] content) {
        return ContentBlockParam.ofDocument(DocumentBlockParam.builder()
                .source(Base64PdfSource.builder().data(Base64.getEncoder().encodeToString(content)).build())
                .build());
    }
}
