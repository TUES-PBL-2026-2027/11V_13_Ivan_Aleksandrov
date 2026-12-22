package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.domain.Email;
import com.intermond.domain.MailKind;
import com.intermond.domain.MailMessage;
import com.intermond.domain.MailRank;
import com.intermond.domain.MailText;
import com.intermond.domain.Todo;
import com.intermond.domain.TodoStatus;
import com.intermond.domain.User;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import com.intermond.repository.EmailRepository;
import com.intermond.repository.TodoRepository;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionOperations;

class TodoSyncServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-22T10:00:00Z");
    private static final User IVAN = new User("oid", "Ivan");

    private final TodoRepository todos = mock(TodoRepository.class);
    private final EmailRepository emails = mock(EmailRepository.class);
    private final AiAnalyzer analyzer = mock(AiAnalyzer.class);
    private final TodoSyncService service =
            new TodoSyncService(todos, emails, analyzer, TransactionOperations.withoutTransaction());
    private final List<Todo> stored = new ArrayList<>();

    @BeforeEach
    void inMemoryTodos() {
        when(todos.save(any())).thenAnswer(call -> store(call.getArgument(0)));
        when(todos.findByEmailUserEntraOid("oid")).thenAnswer(call -> List.copyOf(stored));
        when(todos.findOpen("oid")).thenAnswer(call -> stored.stream()
                .filter(t -> t.getStatus() == TodoStatus.OPEN).toList());
        when(todos.findById(any())).thenAnswer(call -> stored.stream()
                .filter(t -> t.getId().equals(call.getArgument(0))).findFirst());
        when(analyzer.findReply(any(), any())).thenReturn(OptionalInt.empty());
    }

    @Test
    void onlyUnansweredBusinessEmails_becomeRankedTodos() {
        email("load", MailKind.LOAD);
        email("spam", MailKind.UNRELATED);
        email("answered", MailKind.INVOICE);
        email("answeredEarlier", MailKind.INVOICE);
        when(analyzer.rank(any())).thenReturn(List.of(new MailRank(1, 1, "urgent")));

        service.update("oid", List.of(received("load"), received("spam"), received("answered"),
                        received("answeredEarlier"), received("notAnalysed")),
                List.of(sent("s1", "answered", "other", NOW.plusHours(1)),
                        sent("s2", "answeredEarlier", "other", NOW.minusHours(1))));

        assertThat(stored).extracting(t -> t.getEmail().getId()).containsExactly("load", "answeredEarlier");
        assertThat(stored).extracting(Todo::getRank).containsExactly(null, 1);
    }

    @Test
    void nothingNew_makesNoModelCall_andOlderTodosStayOpen() {
        Todo current = store(new Todo(email("m1", MailKind.LOAD)));
        Todo older = store(new Todo(email("old", MailKind.LOAD)));

        service.update("oid", List.of(received("m1")), List.of());

        assertThat(List.of(current, older)).extracting(Todo::getStatus).containsOnly(TodoStatus.OPEN);
        verify(analyzer, never()).rank(any());
        verify(analyzer, never()).findReply(any(), any());
    }

    @Test
    void replyInTheConversation_closesTheTodo() {
        Todo todo = store(new Todo(email("m1", MailKind.LOAD)));

        service.update("oid", List.of(received("m1")), List.of(sent("s1", "m1", "x", NOW.plusHours(1))));

        assertThat(todo.getStatus()).isEqualTo(TodoStatus.DONE);
    }

    @Test
    void newEmailWithTheSameSubject_isCheckedOnce_andClosesTheTodoIfItAnswers() {
        Todo todo = store(new Todo(email("m1", MailKind.LOAD)));
        MailMessage unrelated = sent("s1", "other", "Re: Subject", NOW.plusHours(1));

        service.update("oid", List.of(received("m1")), List.of(unrelated));
        service.update("oid", List.of(received("m1")), List.of(unrelated));
        verify(analyzer, times(1)).findReply(any(), any());
        assertThat(todo.getStatus()).isEqualTo(TodoStatus.OPEN);

        when(analyzer.findReply(any(), argThat(list -> list.size() == 1))).thenReturn(OptionalInt.of(0));
        service.update("oid", List.of(received("m1")),
                List.of(unrelated, sent("s2", "another", "SUBJECT", NOW.plusHours(2))));
        assertThat(todo.getStatus()).isEqualTo(TodoStatus.DONE);
    }

    @Test
    void todoClosedByTheUserWhileRanking_staysClosed_andFailedRankingKeepsTodos() {
        email("m1", MailKind.LOAD);
        when(analyzer.rank(any())).thenAnswer(call -> {
            stored.get(0).close(TodoStatus.DISMISSED);
            return List.of(new MailRank(0, 1, "late"));
        }).thenThrow(new AiException("overloaded"));

        service.update("oid", List.of(received("m1")), List.of());
        assertThat(stored.get(0).getStatus()).isEqualTo(TodoStatus.DISMISSED);

        email("m2", MailKind.LOAD);
        service.update("oid", List.of(received("m1"), received("m2")), List.of());
        assertThat(stored.get(1).getStatus()).isEqualTo(TodoStatus.OPEN);
    }

    private Todo store(Todo todo) {
        ReflectionTestUtils.setField(todo, "id", stored.size() + 1);
        stored.add(todo);
        return todo;
    }

    private Email email(String id, MailKind kind) {
        Email email = new Email(id, IVAN, NOW);
        email.analysed("Subject", "preview", "hash", kind, Map.of());
        when(emails.findById(id)).thenReturn(Optional.of(email));
        return email;
    }

    /** Each received email is in a conversation named after its id. */
    private static MailMessage received(String id) {
        return new MailMessage(id, id, NOW, new MailText("Subject", "body"));
    }

    private static MailMessage sent(String id, String conversation, String subject, OffsetDateTime time) {
        return new MailMessage(id, conversation, time, new MailText(subject, "our answer"));
    }
}
