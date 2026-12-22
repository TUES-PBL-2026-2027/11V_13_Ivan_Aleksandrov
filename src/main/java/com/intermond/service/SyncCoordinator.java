package com.intermond.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

/** Runs mail syncs in the background, at most one at a time per user. */
@Component
public class SyncCoordinator {

    private static final Logger log = LoggerFactory.getLogger(SyncCoordinator.class);

    private final MailSyncService mailSync;
    private final TaskExecutor executor;
    private final Set<String> running = new HashSet<>();
    /** Inbox size to read again, by user, for requests that arrived during a sync. */
    private final Map<String, Integer> rerun = new HashMap<>();

    public SyncCoordinator(MailSyncService mailSync, TaskExecutor executor) {
        this.mailSync = mailSync;
        this.executor = executor;
    }

    /** A request that arrives during a sync makes it run once more, as that sync may have missed the change. */
    public void requestMailSync(String entraOid, int inboxSize) {
        synchronized (this) {
            if (!running.add(entraOid)) {
                rerun.merge(entraOid, inboxSize, Math::max);
                return;
            }
        }
        executor.execute(() -> run(entraOid, inboxSize));
    }

    public synchronized boolean isRunning(String entraOid) {
        return running.contains(entraOid);
    }

    private void run(String entraOid, int inboxSize) {
        Integer size = inboxSize;
        while (size != null) {
            try {
                mailSync.sync(entraOid, size);
            } catch (RuntimeException e) {
                log.error("Mail sync failed", e);
            }
            size = nextRun(entraOid);
        }
    }

    /** Inbox size of the requested rerun, or null when the user's sync is finished. */
    private synchronized Integer nextRun(String entraOid) {
        Integer size = rerun.remove(entraOid);
        if (size == null) {
            running.remove(entraOid);
        }
        return size;
    }
}
