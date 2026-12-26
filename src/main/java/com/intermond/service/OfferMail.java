package com.intermond.service;

import com.intermond.domain.Board;
import com.intermond.domain.Load;
import com.intermond.domain.Offer;
import com.intermond.domain.OfferKind;
import com.intermond.domain.Truck;
import java.math.BigDecimal;
import java.time.LocalDate;

/** The fixed text of the first email to the other side. It never invents a price. */
final class OfferMail {

    private OfferMail() {
    }

    static String subject(Offer offer, Load load) {
        String route = route(offer, load);
        return (bulgarian(offer) ? "Запитване: " : "Enquiry: ") + route;
    }

    /** A load offer is carried by our truck, so the details come from the offer; a truck offer is for our load. */
    static String body(Offer offer, Load load, Truck truck, String ourCompany, String userName) {
        boolean bg = bulgarian(offer);
        StringBuilder text = new StringBuilder();
        text.append(greeting(offer, bg)).append("\n\n");
        text.append(bg ? "Офертата ви още ли е налична?" : "Is this still available?").append("\n");
        text.append(bg ? "Маршрут: " : "Route: ").append(route(offer, load)).append("\n");
        LocalDate date = offer.getDetails().kind() == OfferKind.LOAD ? offer.getDetails().availableOn()
                : load == null ? null : load.getDetails().pickupOn();
        if (date != null) {
            text.append(bg ? "Дата: " : "Date: ").append(date).append("\n");
        }
        BigDecimal weight = offer.getDetails().kind() == OfferKind.LOAD ? offer.getDetails().weightKg()
                : load == null ? null : load.getDetails().weightKg();
        if (weight != null) {
            text.append(bg ? "Тегло: " : "Weight: ").append(plain(weight)).append(" kg\n");
        }
        if (offer.getDetails().kind() == OfferKind.LOAD && truck != null) {
            String plate = truck.getDetails().plate();
            String place = truck.getDetails().location();
            text.append(bg ? "Нашият камион (" + plate + ") е свободен в " + place + "."
                    : "Our truck (" + plate + ") is free in " + place + ".").append("\n");
        }
        text.append("\n");
        BigDecimal price = offer.getDetails().price();
        if (price != null) {
            boolean pays = offer.getDetails().kind() == OfferKind.LOAD;
            text.append(bg ? (pays ? "Предлагате " : "Искате ") : (pays ? "You offer " : "You ask for "))
                    .append(plain(price)).append(" EUR.");
        } else {
            text.append(bg ? "Каква е вашата цена?" : "What is your price?");
        }
        text.append("\n\n").append(bg ? "С уважение," : "Best regards,").append("\n").append(userName);
        if (ourCompany != null) {
            text.append("\n").append(ourCompany);
        }
        return text.toString();
    }

    private static String route(Offer offer, Load load) {
        if (offer.getDetails().kind() == OfferKind.LOAD) {
            return offer.getDetails().origin() + " - " + (offer.getDetails().destination() == null ? "?"
                    : offer.getDetails().destination());
        }
        if (load == null) {
            return offer.getDetails().origin();
        }
        return load.getDetails().origin() + " - " + load.getDetails().destination();
    }

    private static String greeting(Offer offer, boolean bg) {
        String name = offer.getDetails().contactName();
        if (name == null || name.isBlank()) {
            return bg ? "Здравейте," : "Hello,";
        }
        return (bg ? "Здравейте, " : "Hello, ") + name.strip() + ",";
    }

    /** Speditor.net is Bulgarian; every other board is English. */
    private static boolean bulgarian(Offer offer) {
        return offer.getDetails().board() == Board.SPEDITOR_NET;
    }

    private static String plain(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }
}
