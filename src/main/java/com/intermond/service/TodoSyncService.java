package com.intermond.service;

import com.intermond.domain.Email;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailMessage;
import com.intermond.domain.MailRank;
import com.intermond.domain.MailText;
import com.intermond.domain.Todo;
import com.intermond.domain.TodoStatus;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import com.intermond.repository.EmailRepository;
import com.intermond.repository.TodoRepository;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/** Keeps the to-do list equal to the business emails that still need our reply. */
@Service
class TodoSyncService {

    private static final Logger log = LoggerFactory.getLogger(TodoSyncService.class);

    private final TodoRepository todos;
    private final EmailRepository emails;
    private final AiAnalyzer analyzer;
    private final TransactionOperations transaction;

    TodoSyncService(TodoRepository todos, EmailRepository emails, AiAnalyzer analyzer,
            TransactionOperations transaction) {
        this.todos = todos;
        this.emails = emails;
        this.analyzer = analyzer;
        this.transaction = transaction;
    }

    /** Todos of emails older than the given inbox are left open, since we cannot tell if they were answered. */
    void update(String entraOid, List<MailMessage> inbox, List<MailMessage> sent) {
        boolean added = addAndCloseByConversation(entraOid, inbox, sent);
        Map<String, MailText> texts = inbox.stream().collect(Collectors.toMap(MailMessage::id, MailMessage::text));
        try {
            closeAnsweredInAnotherConversation(entraOid, texts, sent);
            if (added) {
                rank(todos.findOpen(entraOid), texts);
            }
        } catch (AiException e) {
            log.warn("To-dos were saved, but not fully checked or ranked", e);
        }
    }

    private boolean addAndCloseByConversation(String entraOid, List<MailMessage> inbox, List<MailMessage> sent) {
        Map<String, OffsetDateTime> lastReply = new HashMap<>();
        sent.stream().filter(s -> s.conversationId() != null)
                .forEach(s -> lastReply.merge(s.conversationId(), s.time(), (a, b) -> a.isAfter(b) ? a : b));
        Map<String, Todo> known = todos.findByEmailUserEntraOid(entraOid).stream()
                .collect(Collectors.toMap(todo -> todo.getEmail().getId(), todo -> todo));
        boolean added = false;
        for (MailMessage message : inbox) {
            Optional<Email> email = emails.findById(message.id());
            if (email.isEmpty()) {
                continue; // its analysis failed, so we do not know yet whether it matters
            }
            OffsetDateTime reply = lastReply.get(message.conversationId());
            boolean needsReply = email.get().getKind() != MailKind.UNRELATED
                    && (reply == null || reply.isBefore(message.time()));
            Todo todo = known.get(message.id());
            if (needsReply && todo == null) {
                todos.save(new Todo(email.get()));
                added = true;
            } else if (!needsReply && todo != null && todo.getStatus() == TodoStatus.OPEN) {
                change(todo, t -> t.close(TodoStatus.DONE));
            }
        }
        return added;
    }

    /** Some replies are sent as a new email. The model decides, but only for equal subjects, to limit paid calls. */
    private void closeAnsweredInAnotherConversation(String entraOid, Map<String, MailText> texts,
            List<MailMessage> sent) {
        for (Todo todo : todos.findOpen(entraOid)) {
            Email email = todo.getEmail();
            String subject = SubjectNormalizer.normalize(email.getSubject());
            List<MailMessage> candidates = sent.stream()
                    .filter(s -> s.time().isAfter(email.getReceivedAt()))
                    .filter(s -> SubjectNormalizer.normalize(s.text().subject()).equals(subject))
                    .filter(s -> !todo.getCheckedSentIds().contains(s.id()))
                    .toList();
            if (candidates.isEmpty()) {
                continue;
            }
            boolean answered = analyzer.findReply(textOf(email, texts),
                    candidates.stream().map(MailMessage::text).toList()).isPresent();
            Set<String> checked = candidates.stream().map(MailMessage::id).collect(Collectors.toSet());
            change(todo, t -> {
                t.markChecked(checked);
                if (answered) {
                    t.close(TodoStatus.DONE);
                }
            });
        }
    }

    /** Ranks are relative, so a new todo means ranking all open ones again. */
    private void rank(List<Todo> open, Map<String, MailText> texts) {
        if (open.isEmpty()) {
            return;
        }
        Map<Integer, MailRank> ranks = analyzer.rank(open.stream().map(t -> textOf(t.getEmail(), texts)).toList())
                .stream().collect(Collectors.toMap(MailRank::index, r -> r, (first, duplicate) -> first));
        for (int i = 0; i < open.size(); i++) {
            MailRank rank = ranks.get(i);
            change(open.get(i), t -> t.rank(rank == null ? null : rank.rank(), rank == null ? null : rank.reason()));
        }
    }

    /** Older emails are not in the inbox we just read, so their stored preview has to do. */
    private static MailText textOf(Email email, Map<String, MailText> texts) {
        return texts.getOrDefault(email.getId(), new MailText(email.getSubject(), email.getPreview()));
    }

    /** Reloads first: the user may have closed the todo while the model was thinking. */
    private void change(Todo stale, Consumer<Todo> change) {
        transaction.executeWithoutResult(status -> todos.findById(stale.getId())
                .filter(todo -> todo.getStatus() == TodoStatus.OPEN).ifPresent(change));
    }
}
