package com.intermond.service;

import com.intermond.port.AiAnalyzer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** Free questions to the model, limited per user because every answer costs money. */
@Service
public class ChatService {

    static final int MESSAGES_PER_HOUR = 20;

    private static final String TOO_MANY = "You can send " + MESSAGES_PER_HOUR
            + " messages per hour. Please try again later.";

    private final AiAnalyzer analyzer;
    private final Clock clock;
    private final Map<String, Deque<Instant>> recent = new ConcurrentHashMap<>();

    @Autowired
    public ChatService(AiAnalyzer analyzer) {
        this(analyzer, Clock.systemUTC());
    }

    ChatService(AiAnalyzer analyzer, Clock clock) {
        this.analyzer = analyzer;
        this.clock = clock;
    }

    public String ask(String entraOid, String prompt) {
        if (!mayAsk(entraOid)) {
            return TOO_MANY;
        }
        return analyzer.chat(prompt);
    }

    /** For the other pages where a user asks the model. */
    void limit(String entraOid) {
        if (!mayAsk(entraOid)) {
            throw new RefusedException(TOO_MANY);
        }
    }

    private boolean mayAsk(String entraOid) {
        Instant now = clock.instant();
        Deque<Instant> sent = recent.computeIfAbsent(entraOid, oid -> new ArrayDeque<>());
        synchronized (sent) {
            while (!sent.isEmpty() && !sent.peekFirst().isAfter(now.minus(Duration.ofHours(1)))) {
                sent.removeFirst();
            }
            return sent.size() < MESSAGES_PER_HOUR && sent.add(now);
        }
    }
}
