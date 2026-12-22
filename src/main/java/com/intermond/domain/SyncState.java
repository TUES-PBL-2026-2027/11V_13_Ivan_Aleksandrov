package com.intermond.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/** Where a user's OneDrive sync stopped. */
@Entity
@Table(name = "sync_state")
public class SyncState {

    @Id
    private Integer userId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    private User user;

    private String onedriveDelta;

    protected SyncState() {
    }

    public SyncState(User user) {
        this.user = user;
    }

    public String getOnedriveDelta() {
        return onedriveDelta;
    }

    public void setOnedriveDelta(String onedriveDelta) {
        this.onedriveDelta = onedriveDelta;
    }
}
