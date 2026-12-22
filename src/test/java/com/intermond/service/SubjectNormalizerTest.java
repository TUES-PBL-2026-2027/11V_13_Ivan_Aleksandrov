package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SubjectNormalizerTest {

    @ParameterizedTest
    @CsvSource({"Offer, offer", "RE: Fw: fwd:Offer, offer", "'  Re:  Offer ', offer", "Regarding: x, regarding: x", "'Re:', ''"})
    void removesReplyAndForwardPrefixes(String subject, String expected) {
        assertThat(SubjectNormalizer.normalize(subject)).isEqualTo(expected);
    }
}
