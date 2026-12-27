package com.intermond.demo;

import com.intermond.domain.Board;
import com.intermond.domain.BodyType;
import com.intermond.domain.FileSummary;
import com.intermond.domain.FleetChange;
import com.intermond.domain.InvoiceData;
import com.intermond.domain.LoadData;
import com.intermond.domain.MailContext;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailRank;
import com.intermond.domain.MailText;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.OfferVerdict;
import com.intermond.domain.TruckDetails;
import com.intermond.domain.TruckStatus;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/** Answers by keyword, a little slowly like the real model. Asking the chat to "fail" shows the error. */
class DemoAnalyzer implements AiAnalyzer {

    private static final Pattern PER_KM = Pattern.compile("([0-9.]+) EUR/km");

    @Override
    public MailKind classify(MailText mail, MailContext context) {
        think(200);
        if (mail.subject().startsWith("Invoice")) {
            return MailKind.INVOICE;
        }
        return mail.subject().startsWith("Load") || mail.subject().startsWith("Заявка") ? MailKind.LOAD : MailKind.UNRELATED;
    }

    @Override
    public InvoiceData extractInvoice(MailText mail, MailContext context) {
        return new InvoiceData("Acme Logistics", new BigDecimal("1850.00"));
    }

    @Override
    public LoadData extractLoad(MailText mail, MailContext context) {
        return new LoadData("Steelworks OOD", "Plovdiv", "Hamburg", null);
    }

    @Override
    public List<MailRank> rank(List<MailText> mails) {
        return IntStream.range(0, mails.size())
                .mapToObj(i -> new MailRank(i, i + 1, "The sender asks for an answer by tomorrow.")).toList();
    }

    @Override
    public OptionalInt findReply(MailText received, List<MailText> sent) {
        return OptionalInt.empty();
    }

    @Override
    public String draftReply(MailText mail, String ourCompany) {
        think(1000);
        return "Hello,\n\nThank you for your email. We will confirm by the end of the day.\n\nKind regards,\n" + ourCompany;
    }

    @Override
    public FileSummary summarizeFile(String name, byte[] content) {
        think(200);
        return new FileSummary("document", "An invented summary of " + name + ". It lists the goods, the route and "
                + "the agreed price, and it is long enough to need more than one line.");
    }

    @Override
    public String chat(String prompt) {
        think(1000);
        if (prompt.contains("fail")) {
            throw new AiException("Demo failure");
        }
        return "You asked: " + prompt + "\n\nThis is an invented answer.";
    }

    @Override
    public FleetChange readFleetChange(String text, List<String> fleet, LocalDate today) {
        think(200);
        return new FleetChange(OfferKind.TRUCK, null, null, new TruckDetails("PA 9012 EK", "Volvo FH", "Sofia, BG",
                today, new BigDecimal("24000.00"), TruckStatus.FREE, null));
    }

    @Override
    public OfferDetails readOffer(String ad, LocalDate today) {
        think(200);
        return new OfferDetails(Board.SPEDITOR_NET, OfferKind.LOAD, "Demo Client OOD", "Plovdiv, BG", "Hamburg, DE",
                today.plusDays(2), new BigDecimal("12000.00"), new BigDecimal("1450.00"), "Demo contact",
                "+359 2 000 0002", "contact2@example.com", BodyType.TILT);
    }

    /** Good when the price per km on the offer line is 1.2 EUR or more. */
    @Override
    public List<OfferVerdict> judgeOffers(String ours, List<String> offers, LocalDate today) {
        think(200);
        return IntStream.range(0, offers.size()).mapToObj(i -> {
            Matcher price = PER_KM.matcher(offers.get(i));
            boolean found = price.find();
            // For our load we pay the truck, so there a low price is good.
            boolean good = found && Double.parseDouble(price.group(1)) >= 1.2 != ours.startsWith("LOAD");
            return new OfferVerdict(i, good, good ? "Good price per km for this lane." : "The price per km is not good enough.");
        }).toList();
    }

    @Override
    public String explainPrice(String facts) {
        think(200);
        return "The suggestion is the middle of similar offers on the boards, scaled to this distance and load.";
    }

    private static void think(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
