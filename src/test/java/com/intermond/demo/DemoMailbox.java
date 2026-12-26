package com.intermond.demo;

import com.intermond.domain.MailMessage;
import com.intermond.domain.MailText;
import com.intermond.port.MailClient;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** 35 invented emails, with the lengths and characters that tend to break a layout. */
class DemoMailbox implements MailClient {

    private static final List<MailText> SAMPLES = List.of(
            new MailText("Invoice 2026-118 for transport Sofia - Munich",
                    "Dear partner,\n\nPlease find our invoice for 1 850.00 EUR, due on Friday.\n\nAcme Logistics"),
            new MailText("Load: 22 t steel coils, Plovdiv to Hamburg",
                    "Hello,\n\nWe need a truck for 22 000 kg on Monday. Can you confirm today?\n\nSteelworks OOD"),
            new MailText("Заявка за транспорт Варна - Букурещ, 8 палета",
                    "Здравейте,\n\nТърсим камион за 8 палета, 4 200 кг. Моля за оферта до утре.\n\nМоре Транс ЕООД"),
            new MailText("Weekly newsletter: fuel prices, road closures and everything else that happened in European "
                    + "road freight this week, including a very long subject line",
                    "Fuel prices fell slightly.\n\n" + "Road works continue on the A1. ".repeat(120)),
            new MailText("(no subject)", ""),
            new MailText("Invoice <b>INV/77</b> & credit note",
                    "https://example.com/" + "averylongaddresswithoutspaces".repeat(8) + "\n\nTotal: 312.40 EUR"),
            new MailText("Lunch on Thursday?", "Are you free at 12:30?"));

    private final List<MailMessage> inbox = new ArrayList<>();

    DemoMailbox() {
        OffsetDateTime now = OffsetDateTime.now();
        for (int i = 0; i < 35; i++) {
            MailText text = SAMPLES.get(i % SAMPLES.size());
            String subject = i < SAMPLES.size() ? text.subject() : text.subject() + " (" + i + ")";
            inbox.add(new MailMessage("mail/" + i, "conversation-" + i, now.minusHours(5L * i + 1),
                    new MailText(subject, text.body())));
        }
    }

    @Override
    public List<MailMessage> inbox(String entraOid, int limit) {
        return inbox.subList(0, Math.min(limit, inbox.size()));
    }

    @Override
    public List<MailMessage> sent(String entraOid, int limit) {
        return replies(entraOid, "conversation-0");
    }

    @Override
    public MailMessage message(String entraOid, String messageId) {
        return inbox.stream().filter(mail -> mail.id().equals(messageId)).findFirst().orElseThrow();
    }

    /** Only the first email has been answered. */
    @Override
    public List<MailMessage> replies(String entraOid, String conversationId) {
        return conversationId.equals("conversation-0")
                ? List.of(new MailMessage("sent/0", conversationId, inbox.get(0).time().plusMinutes(30),
                        new MailText("Re: " + inbox.get(0).text().subject(), "Thank you, we will pay on Friday.")))
                : List.of();
    }

    /** Nothing leaves the demo. */
    @Override
    public void send(String entraOid, String to, String subject, String text) {
    }
}
