package com.intermond.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DealTest {

    @ParameterizedTest
    @CsvSource({"1050, true", "1050.01, false", "900, true"})
    void truckOffer_mayNotCostMoreThanTheTargetPlusTolerance(String price, boolean allowed) {
        assertThat(deal(OfferKind.TRUCK, new BigDecimal("1000")).allows(new BigDecimal(price), 5)).isEqualTo(allowed);
    }

    @ParameterizedTest
    @CsvSource({"950, true", "949.99, false", "1200, true"})
    void loadOffer_mustEarnAtLeastTheTargetMinusTolerance(String price, boolean allowed) {
        assertThat(deal(OfferKind.LOAD, new BigDecimal("1000")).allows(new BigDecimal(price), 5)).isEqualTo(allowed);
    }

    @Test
    void noTarget_allowsNothing_untilAManagerApprovesAPrice() {
        Deal deal = deal(OfferKind.TRUCK, null);
        assertThat(deal.allows(new BigDecimal("1000"), 5)).isFalse();

        deal.agreeOn(new BigDecimal("1200"), 5);
        assertThat(deal.getStatus()).isEqualTo(DealStatus.PRICE_CHECK);
        deal.approve();

        assertThat(deal.allows(new BigDecimal("1200.00"), 5)).isTrue();
        assertThat(deal.allows(new BigDecimal("1201"), 5)).isFalse();
    }

    @Test
    void agreedPriceWithinTolerance_isAgreedAtOnce() {
        Deal deal = deal(OfferKind.LOAD, new BigDecimal("1000"));

        deal.agreeOn(new BigDecimal("980"), 5);

        assertThat(deal.getStatus()).isEqualTo(DealStatus.AGREED);
        assertThat(deal.isApproved()).isFalse();
    }

    @Test
    void agreedPriceTooFar_waitsForAManager_andRejectReopensTheDeal() {
        Deal deal = deal(OfferKind.TRUCK, new BigDecimal("1000"));

        deal.agreeOn(new BigDecimal("1100"), 5);
        assertThat(deal.getStatus()).isEqualTo(DealStatus.PRICE_CHECK);

        deal.reject();
        assertThat(deal.getStatus()).isEqualTo(DealStatus.OPEN);
        assertThat(deal.getAgreedPrice()).isNull();
    }

    @Test
    void newAgreement_clearsEarlierApproval() {
        Deal deal = deal(OfferKind.TRUCK, new BigDecimal("1000"));
        deal.agreeOn(new BigDecimal("1100"), 5);
        deal.approve();

        deal.agreeOn(new BigDecimal("1300"), 5);

        assertThat(deal.isApproved()).isFalse();
        assertThat(deal.getStatus()).isEqualTo(DealStatus.PRICE_CHECK);
    }

    @Test
    void targetSetLater_checksTheAgreedPriceAgain() {
        Deal deal = deal(OfferKind.LOAD, null);
        deal.agreeOn(new BigDecimal("800"), 5);

        deal.setTarget(new BigDecimal("1000"), 5);
        assertThat(deal.getStatus()).isEqualTo(DealStatus.PRICE_CHECK);

        deal.setTarget(new BigDecimal("800"), 5);
        assertThat(deal.getStatus()).isEqualTo(DealStatus.AGREED);
    }

    @Test
    void targetSetWhileOpen_doesNotChangeTheStatus() {
        Deal deal = deal(OfferKind.TRUCK, null);

        deal.setTarget(new BigDecimal("1000"), 5);

        assertThat(deal.getStatus()).isEqualTo(DealStatus.OPEN);
        assertThat(deal.getTargetPrice()).isEqualByComparingTo("1000");
    }

    @Test
    void targetIsCopiedFromTheLoad() {
        assertThat(deal(OfferKind.LOAD, new BigDecimal("1000")).getTargetPrice()).isEqualByComparingTo("1000");
    }

    @Test
    void sent_keepsTheTextAsDraftAndAsSent() {
        Deal deal = deal(OfferKind.LOAD, null);

        deal.sent("Is it free?");

        assertThat(deal.getDraft()).isEqualTo("Is it free?");
        assertThat(deal.getSentText()).isEqualTo("Is it free?");
        assertThat(deal.getSentAt()).isNotNull();
    }

    @Test
    void dropped_isDropped() {
        Deal deal = deal(OfferKind.LOAD, null);

        deal.drop();

        assertThat(deal.getStatus()).isEqualTo(DealStatus.DROPPED);
    }

    private static Deal deal(OfferKind kind, BigDecimal target) {
        Offer offer = new Offer(new BoardOffer("ext-1", new OfferDetails(Board.OTHER, kind, "Acme", "Sofia, BG",
                null, null, null, null, null, null, null, null)));
        Load load = new Load(new LoadDetails("Acme", true, "Sofia, BG", "Berlin, DE", null, null, LoadStatus.OPEN,
                null), "test");
        load.setTargetPrice(target);
        return new Deal(offer, load, null, new User("oid-ivan", "Ivan"), "Subject", "Draft");
    }
}
