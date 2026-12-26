package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PricesTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"1450 EUR | 1450", "1450 euros | 1450", "1450 € | 1450", "€1450 | 1450",
            "1,450 EUR | 1450", "1 450 EUR | 1450", "1.450,50 EUR | 1450.50", "1,450.50 EUR | 1450.50",
            "1450.50 EUR | 1450.50", "1600 евро | 1600", "1 600 евро | 1600", "28.12.2026 1450 EUR | 1450", "1\u00A0450 € | 1450", "ЕВРО 1450 | 1450"})
    void readsTheNumberNextToEur(String text, String expected) {
        assertThat(Prices.in(text)).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal(expected));
    }

    @Test
    void readsEveryPrice() {
        assertThat(Prices.in("from 1450 EUR to 1600 EUR")).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("1450"), new BigDecimal("1600"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1200 kg", "28.12.2026", "1600 is fine", "Pallets: 12",
            "A Euro 6 truck", "Влекач Евро 5, 33 евро палета", "33 euro pallets"})
    void weightsDatesAndBareNumbers_areNoPrice(String text) {
        assertThat(Prices.in(text)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.6k EUR", "1,6 хил. евро"})
    void pricesWritten_withK_areRefused(String text) {
        assertThatThrownBy(() -> Prices.in(text)).isInstanceOf(RefusedException.class)
                .hasMessage("Write each price as a number and EUR.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"price: 1600", "rate 1600", "цена 1600", "1450,- EUR", "all prices in EUR",
            "1400 EUR, but the last price is 1600"})
    void numbersAfterPriceWithoutCurrency_areRefused(String text) {
        assertThatThrownBy(() -> Prices.in(text)).isInstanceOf(RefusedException.class)
                .hasMessage("Write each price as a number and EUR.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1500 BGN", "1500 лв", "$1500", "£1500", "1500 zł", "1500 CZK", "USD 1500"})
    void otherCurrencies_areRefused(String text) {
        assertThatThrownBy(() -> Prices.in(text)).isInstanceOf(RefusedException.class)
                .hasMessage("Write prices in EUR.");
    }
}
