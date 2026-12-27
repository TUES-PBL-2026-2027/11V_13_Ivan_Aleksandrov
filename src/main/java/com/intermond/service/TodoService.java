package com.intermond.service;

import com.intermond.domain.Todo;
import com.intermond.domain.TodoStatus;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.MailClient;
import com.intermond.repository.TodoRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What the user does with their to-do list. */
@Service
public class TodoService {

    private final TodoRepository todos;
    private final MailClient mailbox;
    private final AiAnalyzer analyzer;
    private final CompanyService companies;
    private final ChatService chat;

    public TodoService(TodoRepository todos, MailClient mailbox, AiAnalyzer analyzer, CompanyService companies,
            ChatService chat) {
        this.todos = todos;
        this.mailbox = mailbox;
        this.analyzer = analyzer;
        this.companies = companies;
        this.chat = chat;
    }

    /** Most urgent first. */
    public List<Todo> open(String entraOid) {
        return todos.findOpen(entraOid);
    }

    @Transactional
    public void close(String entraOid, int todoId, TodoStatus status) {
        find(entraOid, todoId).close(status);
    }

    /** Only a suggestion: replies are sent by the user, from Outlook. */
    public String draftReply(String entraOid, int todoId) {
        String emailId = find(entraOid, todoId).getEmail().getId();
        chat.limit(entraOid);
        return analyzer.draftReply(mailbox.message(entraOid, emailId).text(), companies.ourCompany().orElse(null));
    }

    private Todo find(String entraOid, int todoId) {
        return todos.findByIdAndEmailUserEntraOid(todoId, entraOid).orElseThrow(NotFoundException::new);
    }
}
