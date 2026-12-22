package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.port.AiAnalyzer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ChatServiceTest {

    private final AiAnalyzer analyzer = mock(AiAnalyzer.class);
    private final Clock clock = mock(Clock.class);
    private final ChatService chat = new ChatService(analyzer, clock);

    @Test
    void hourlyLimit_isPerUser_andEndsAfterAnHour() {
        Instant start = Instant.parse("2026-12-22T10:00:00Z");
        when(clock.instant()).thenReturn(start);
        when(analyzer.chat("hi")).thenReturn("hello");

        for (int i = 0; i < ChatService.MESSAGES_PER_HOUR; i++) {
            assertThat(chat.ask("ivan", "hi")).isEqualTo("hello");
        }
        assertThat(chat.ask("ivan", "hi")).contains("20 messages per hour");
        assertThat(chat.ask("other", "hi")).isEqualTo("hello");
        verify(analyzer, times(ChatService.MESSAGES_PER_HOUR + 1)).chat("hi");

        when(clock.instant()).thenReturn(start.plus(Duration.ofHours(1)));
        assertThat(chat.ask("ivan", "hi")).isEqualTo("hello");
    }
}
