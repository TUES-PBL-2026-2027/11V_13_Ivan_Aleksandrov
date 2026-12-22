package com.intermond.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A OneDrive file with the type and summary the model gave it. */
@Entity
@Table(name = "files")
public class DriveFile {

    private static final String NOT_READ = "Not read: ";

    @Id
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;

    private String name;

    private String source;

    private String type;

    private String summary;

    protected DriveFile() {
    }

    public DriveFile(String id, User user, String name, String source) {
        this.id = id;
        this.user = user;
        this.name = name;
        this.source = source;
    }

    public void analysed(String type, String summary) {
        this.type = type;
        this.summary = summary;
    }

    /** Keeps the file in the list with the reason, so the user sees that it was noticed. */
    public void notRead(String type, String reason) {
        analysed(type, NOT_READ + reason);
    }

    public boolean isRead() {
        return !summary.startsWith(NOT_READ);
    }

    public String getName() {
        return name;
    }

    public String getId() {
        return id;
    }

    public String getSource() {
        return source;
    }

    public String getType() {
        return type;
    }

    public String getSummary() {
        return summary;
    }
}
