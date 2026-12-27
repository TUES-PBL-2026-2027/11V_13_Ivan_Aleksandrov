package com.intermond.service;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the prices in a text by rule: a number next to EUR. What looks like a price but cannot be read is refused. */
final class Prices {

    private static final String NUMBER = "\\d+(?:[ .,]\\d{3}(?!\\d))*(?:[.,]\\d{1,2}(?!\\d))?";
    private static final String EUR = "(?:euros?|eur|€|евро)(?!\\p{L})";
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    private static final Pattern PRICE = Pattern.compile(
            "(?<![\\d.,])(" + NUMBER + ")\\s*" + EUR + "|" + EUR + "\\s*(" + NUMBER + ")", FLAGS);
    private static final Pattern OTHER_CURRENCY = Pattern.compile(
            "\\d\\s*(?:bgn|лева|лв\\.?|usd|gbp|pln|ron|lei|czk|huf|try|zł|\\$|£)(?!\\p{L})"
                    + "|(?:bgn|usd|gbp|pln|ron|czk|huf|try|\\$|£)\\s*\\d", FLAGS);
    private static final Pattern THOUSANDS_K = Pattern.compile("\\d\\s*(?:k|хил)(?!\\p{L})", FLAGS);
    /** What is left once the readable prices are replaced by the mark: "1450,- EUR" or "price: 1600". */
    private static final String READ = "§";
    private static final Pattern UNREADABLE = Pattern.compile(
            EUR + "|(?:price|rate|цена|навло)[^\\d" + READ + "]{0,20}\\d", FLAGS);
    /** Euro 6 engines and euro pallets are not money. */
    private static final Pattern NOT_MONEY = Pattern.compile(
            "(?:euro|евро)[\\s-]*(?:[1-7](?!\\d|[.,]\\d)|pal\\p{L}*|пал\\p{L}*)", FLAGS);

    private static final String WRITE_AS_NUMBER = "Write each price as a number and EUR.";

    private Prices() {
    }

    static List<BigDecimal> in(String original) {
        String text = NOT_MONEY.matcher(plain(original)).replaceAll("");
        if (OTHER_CURRENCY.matcher(text).find()) {
            throw new RefusedException("Write prices in EUR.");
        }
        if (THOUSANDS_K.matcher(text).find()) {
            throw new RefusedException(WRITE_AS_NUMBER);
        }
        List<BigDecimal> prices = new ArrayList<>();
        Matcher m = PRICE.matcher(text);
        while (m.find()) {
            prices.add(parse(m.group(1) != null ? m.group(1) : m.group(2)));
        }
        if (UNREADABLE.matcher(PRICE.matcher(text).replaceAll(READ)).find()) {
            throw new RefusedException(WRITE_AS_NUMBER);
        }
        return prices;
    }

    /** Without invisible characters and special forms of letters, digits and spaces, which could hide a price. */
    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC).replaceAll("\\p{Cf}", "");
    }

    /** The last separator is the decimal one unless exactly three digits follow it, which groups thousands. */
    private static BigDecimal parse(String number) {
        String digits = number.replace(" ", "");
        int last = Math.max(digits.lastIndexOf('.'), digits.lastIndexOf(','));
        if (last < 0) {
            return new BigDecimal(digits);
        }
        String group = digits.substring(last + 1);
        if (group.length() == 3) {
            return new BigDecimal(digits.replaceAll("[.,]", ""));
        }
        return new BigDecimal(digits.substring(0, last).replaceAll("[.,]", "") + "." + group);
    }
}
