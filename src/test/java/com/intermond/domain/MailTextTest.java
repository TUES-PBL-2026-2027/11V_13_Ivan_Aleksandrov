package com.intermond.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MailTextTest {

    @Test
    void bodyStart_isCutAtTheLimit_butNeverInsideAnEmoji() {
        MailText mail = new MailText("Hi", "ab\uD83D\uDE9Acd");

        assertThat(mail.bodyStart(2)).isEqualTo("ab");
        assertThat(mail.bodyStart(3)).isEqualTo("ab");
        assertThat(mail.bodyStart(4)).isEqualTo("ab\uD83D\uDE9A");
        assertThat(mail.bodyStart(100)).isEqualTo(mail.body());
    }

    @Test
    void nulCharacters_areRemoved_becausePostgresCannotStoreThem() {
        assertThat(new MailText("a\0b", "\0c")).isEqualTo(new MailText("ab", "c"));
    }
}
