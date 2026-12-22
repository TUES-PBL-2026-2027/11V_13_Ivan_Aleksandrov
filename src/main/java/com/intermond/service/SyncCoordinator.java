package com.intermond.service;

import java.util.HashSet;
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
    private final Set<String> rerun = new HashSet<>();

    public SyncCoordinator(MailSyncService mailSync, TaskExecutor executor) {
        this.mailSync = mailSync;
        this.executor = executor;
    }

    /** A request that arrives during a sync makes it run once more, as that sync may have missed the change. */
    public void requestMailSync(String entraOid) {
        synchronized (this) {
            if (!running.add(entraOid)) {
                rerun.add(entraOid);
                return;
            }
        }
        executor.execute(() -> run(entraOid));
    }

    public synchronized boolean isRunning(String entraOid) {
        return running.contains(entraOid);
    }

    private void run(String entraOid) {
        do {
            try {
                mailSync.sync(entraOid);
            } catch (RuntimeException e) {
                log.error("Mail sync failed", e);
            }
        } while (shouldRunAgain(entraOid));
    }

    private synchronized boolean shouldRunAgain(String entraOid) {
        if (rerun.remove(entraOid)) {
            return true;
        }
        running.remove(entraOid);
        return false;
    }
}
