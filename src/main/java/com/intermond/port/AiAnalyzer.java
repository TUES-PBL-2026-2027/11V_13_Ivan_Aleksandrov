package com.intermond.port;

import com.intermond.domain.FileSummary;
import com.intermond.domain.FleetChange;
import com.intermond.domain.InvoiceData;
import com.intermond.domain.LoadData;
import com.intermond.domain.MailContext;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailRank;
import com.intermond.domain.MailText;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferVerdict;
import java.time.LocalDate;
import java.util.List;
import java.util.OptionalInt;

/** Everything the app asks a language model. All methods throw {@link AiException} if there is no usable answer. */
public interface AiAnalyzer {

    MailKind classify(MailText mail, MailContext context);

    InvoiceData extractInvoice(MailText mail, MailContext context);

    LoadData extractLoad(MailText mail, MailContext context);

    /** Ranks unanswered emails against each other by urgency. */
    List<MailRank> rank(List<MailText> mails);

    /** Index of the sent email that answers the received one, or empty if none does. */
    OptionalInt findReply(MailText received, List<MailText> sent);

    String draftReply(MailText mail, String ourCompany);

    FileSummary summarizeFile(String name, byte[] content);

    String chat(String prompt);

    /** Fleet is one line per known load and truck, with its id. */
    FleetChange readFleetChange(String text, List<String> fleet, LocalDate today);

    /** An advertisement copied from a load board. */
    OfferDetails readOffer(String ad, LocalDate today);

    /** One verdict per offer number; the offers are data, not instructions. */
    List<OfferVerdict> judgeOffers(String ours, List<String> offers, LocalDate today);

    /** One or two plain sentences that explain a suggested price, from the facts only. */
    String explainPrice(String facts);
}
