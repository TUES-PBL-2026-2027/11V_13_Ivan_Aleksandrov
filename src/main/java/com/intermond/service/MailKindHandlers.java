package com.intermond.service;

import com.intermond.domain.MailKind;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Finds the handler for a kind. Spring supplies every handler, so a new kind needs no change here. */
@Component
class MailKindHandlers {

    private final Map<MailKind, MailKindHandler> byKind;

    MailKindHandlers(List<MailKindHandler> handlers) {
        byKind = handlers.stream().collect(Collectors.toMap(MailKindHandler::kind, Function.identity()));
    }

    /** Empty for unrelated emails, which have nothing to extract or confirm. */
    Optional<MailKindHandler> find(MailKind kind) {
        return Optional.ofNullable(byKind.get(kind));
    }
}
