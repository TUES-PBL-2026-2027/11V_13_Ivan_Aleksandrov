package com.intermond.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** An inbox email with the cached AI analysis; the hash tells whether it must be analysed again. */
@Entity
@Table(name = "emails")
public class Email {

    @Id
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;

    private String subject;

    private MailKind kind;

    private String contentHash;

    /** Extracted fields; they differ per kind and are unconfirmed, so they stay JSON until confirmed. */
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> data;

    private OffsetDateTime receivedAt;

    private String preview;

    /** Only set by EmailRepository.markConfirmed, so a sync saving an older copy cannot undo it. */
    @Column(insertable = false, updatable = false)
    private boolean confirmed;

    protected Email() {
    }

    public Email(String id, User user, OffsetDateTime receivedAt) {
        this.id = id;
        this.user = user;
        this.receivedAt = receivedAt;
    }

    /** Replaces the analysis after the subject, body or our replies changed. */
    public void analysed(String subject, String preview, String contentHash, MailKind kind, Map<String, Object> data) {
        this.subject = subject;
        this.preview = preview;
        this.contentHash = contentHash;
        this.kind = kind;
        this.data = Map.copyOf(data);
    }

    public String getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getSubject() {
        return subject;
    }

    public MailKind getKind() {
        return kind;
    }

    public String getContentHash() {
        return contentHash;
    }

    public Map<String, Object> getData() {
        return data;
    }

    public OffsetDateTime getReceivedAt() {
        return receivedAt;
    }

    public String getPreview() {
        return preview;
    }

    public boolean isConfirmed() {
        return confirmed;
    }
}
