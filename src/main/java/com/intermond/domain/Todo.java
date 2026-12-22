package com.intermond.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;

/** An unanswered email the user should reply to, ranked by urgency (1 = most urgent). */
@Entity
@Table(name = "todos")
public class Todo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    private Email email;

    private String reason;

    private Integer rank;

    private TodoStatus status = TodoStatus.OPEN;

    @ElementCollection
    @CollectionTable(name = "todo_checked_sent", joinColumns = @JoinColumn(name = "todo_id"))
    @Column(name = "sent_id")
    private Set<String> checkedSentIds = new HashSet<>();

    protected Todo() {
    }

    public Todo(Email email) {
        this.email = email;
    }

    public void rank(Integer rank, String reason) {
        this.rank = rank;
        this.reason = reason;
    }

    public void close(TodoStatus status) {
        this.status = status;
    }

    /** Remembers sent emails already compared with this todo, so the model is not asked twice. */
    public void markChecked(Set<String> sentIds) {
        checkedSentIds.addAll(sentIds);
    }

    public Integer getId() {
        return id;
    }

    public Email getEmail() {
        return email;
    }

    public String getReason() {
        return reason;
    }

    public Integer getRank() {
        return rank;
    }

    public TodoStatus getStatus() {
        return status;
    }

    public Set<String> getCheckedSentIds() {
        return Set.copyOf(checkedSentIds);
    }
}
