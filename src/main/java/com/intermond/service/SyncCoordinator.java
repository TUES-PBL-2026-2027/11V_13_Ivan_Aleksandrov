package com.intermond.service;

import com.intermond.port.NotSignedInException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

/** Runs syncs in the background, at most one of each type at a time per user. */
@Component
public class SyncCoordinator {

    public enum Type { MAIL, FILES }

    private record Job(Type type, String entraOid) {
    }

    private static final Logger log = LoggerFactory.getLogger(SyncCoordinator.class);

    private final MailSyncService mailSync;
    private final FileSyncService fileSync;
    private final TaskExecutor executor;
    private final Set<Job> running = new HashSet<>();
    private final Set<Job> failed = new HashSet<>();
    /** Inbox size to read again (unused for files), for requests that arrived during a sync. */
    private final Map<Job, Integer> rerun = new HashMap<>();

    public SyncCoordinator(MailSyncService mailSync, FileSyncService fileSync,
            @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.mailSync = mailSync;
        this.fileSync = fileSync;
        this.executor = executor;
    }

    public void requestMailSync(String entraOid, int inboxSize) {
        request(new Job(Type.MAIL, entraOid), inboxSize);
    }

    public void requestFileSync(String entraOid) {
        request(new Job(Type.FILES, entraOid), 0);
    }

    public synchronized boolean isRunning(Type type, String entraOid) {
        return running.contains(new Job(type, entraOid));
    }

    public synchronized boolean hasFailed(Type type, String entraOid) {
        return failed.contains(new Job(type, entraOid));
    }

    /** A request that arrives during a sync makes it run once more, as that sync may have missed the change. */
    private void request(Job job, int inboxSize) {
        synchronized (this) {
            if (!running.add(job)) {
                rerun.merge(job, inboxSize, Math::max);
                return;
            }
        }
        executor.execute(() -> run(job, inboxSize));
    }

    private void run(Job job, int inboxSize) {
        Integer size = inboxSize;
        while (size != null) {
            boolean ok = sync(job, size);
            size = nextRun(job, ok);
        }
    }

    private boolean sync(Job job, int inboxSize) {
        try {
            switch (job.type()) {
                case MAIL -> mailSync.sync(job.entraOid(), inboxSize);
                case FILES -> fileSync.sync(job.entraOid());
            }
            return true;
        } catch (NotSignedInException e) {
            log.info("{} sync skipped until the user signs in again", job.type());
            return false;
        } catch (RuntimeException e) {
            log.error("{} sync failed", job.type(), e);
            return false;
        }
    }

    /** Inbox size of the requested rerun, or null when this job is finished. */
    private synchronized Integer nextRun(Job job, boolean ok) {
        if (ok) {
            failed.remove(job);
        } else {
            failed.add(job);
        }
        Integer size = rerun.remove(job);
        if (size == null) {
            running.remove(job);
        }
        return size;
    }
}
