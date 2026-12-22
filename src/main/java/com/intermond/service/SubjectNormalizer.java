package com.intermond.service;

import java.util.Locale;
import java.util.regex.Pattern;

/** Makes the subjects of an email and its replies comparable. */
final class SubjectNormalizer {

    private static final Pattern PREFIXES = Pattern.compile("^(\\s*(re|fw|fwd):)+");

    private SubjectNormalizer() {
    }

    static String normalize(String subject) {
        return PREFIXES.matcher(subject.toLowerCase(Locale.ROOT)).replaceFirst("").strip();
    }
}
