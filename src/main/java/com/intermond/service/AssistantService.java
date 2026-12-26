package com.intermond.service;

import com.intermond.domain.FleetChange;
import com.intermond.domain.Load;
import com.intermond.domain.LoadDetails;
import com.intermond.domain.OfferDetails;
import com.intermond.domain.OfferKind;
import com.intermond.domain.Truck;
import com.intermond.domain.TruckDetails;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** Reads a sentence or an advertisement into a form. The AI only fills in the form; a person saves it. */
@Service
public class AssistantService {

    private static final String UNREADABLE = "The AI could not read this. Fill in the form instead.";

    private final AiAnalyzer analyzer;
    private final ChatService chat;
    private final FleetService fleet;

    public AssistantService(AiAnalyzer analyzer, ChatService chat, FleetService fleet) {
        this.analyzer = analyzer;
        this.chat = chat;
        this.fleet = fleet;
    }

    /** Fields the AI left empty are taken from the saved entry, so a sentence can change only a few fields. */
    public FleetChange readFleetChange(String entraOid, String text) {
        limit(entraOid);
        FleetChange change;
        try {
            change = analyzer.readFleetChange(text, fleetLines(), LocalDate.now());
        } catch (AiException e) {
            throw new RefusedException(UNREADABLE);
        }
        Integer id = existing(change.kind(), change.id()) ? change.id() : null;
        if (change.kind() == OfferKind.LOAD) {
            LoadDetails current = id == null ? null : fleet.load(id).getDetails();
            return new FleetChange(change.kind(), id, change.load() == null ? null : change.load().over(current), null);
        }
        TruckDetails current = id == null ? null : fleet.truck(id).getDetails();
        return new FleetChange(change.kind(), id, null, change.truck() == null ? null : change.truck().over(current));
    }

    public OfferDetails readAd(String entraOid, String ad) {
        limit(entraOid);
        try {
            return analyzer.readOffer(ad, LocalDate.now());
        } catch (AiException e) {
            throw new RefusedException(UNREADABLE);
        }
    }

    private void limit(String entraOid) {
        if (!chat.mayAsk(entraOid)) {
            throw new RefusedException("You can send " + ChatService.MESSAGES_PER_HOUR
                    + " messages per hour. Please try again later.");
        }
    }

    private boolean existing(OfferKind kind, Integer id) {
        if (id == null) {
            return false;
        }
        try {
            if (kind == OfferKind.LOAD) {
                fleet.load(id);
            } else {
                fleet.truck(id);
            }
            return true;
        } catch (NotFoundException e) {
            return false;
        }
    }

    private List<String> fleetLines() {
        List<String> lines = new ArrayList<>();
        for (Load l : fleet.loads()) {
            LoadDetails d = l.getDetails();
            lines.add("LOAD " + l.getId() + ": " + d.client() + ", " + d.origin() + " -> " + d.destination() + ", "
                    + d.status());
        }
        for (Truck t : fleet.trucks()) {
            TruckDetails d = t.getDetails();
            lines.add("TRUCK " + t.getId() + ": " + d.plate() + ", " + d.location() + ", " + d.status());
        }
        return lines;
    }
}
