package com.intermond.service;

import com.intermond.domain.DriveChanges;
import com.intermond.domain.DriveFile;
import com.intermond.domain.DriveItem;
import com.intermond.domain.FileSummary;
import com.intermond.domain.SyncState;
import com.intermond.domain.User;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import com.intermond.port.DriveClient;
import com.intermond.port.FileUnavailableException;
import com.intermond.repository.DriveFileRepository;
import com.intermond.repository.SyncStateRepository;
import com.intermond.repository.UserRepository;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.util.StringUtils;

/** Summarises OneDrive files that are new since the last sync. */
@Service
public class FileSyncService {

    static final int MAX_BYTES = 2_000_000;
    /** The first sync lists the whole drive, so older files are skipped to limit paid calls. */
    private static final Duration RECENT = Duration.ofDays(7);
    private static final Set<String> READABLE = Set.of("pdf", "txt", "csv", "md", "json", "xml");
    private static final Logger log = LoggerFactory.getLogger(FileSyncService.class);

    private final DriveClient drive;
    private final AiAnalyzer analyzer;
    private final DriveFileRepository files;
    private final SyncStateRepository states;
    private final UserRepository users;
    private final TransactionOperations transaction;

    FileSyncService(DriveClient drive, AiAnalyzer analyzer, DriveFileRepository files, SyncStateRepository states,
            UserRepository users, TransactionOperations transaction) {
        this.drive = drive;
        this.analyzer = analyzer;
        this.files = files;
        this.states = states;
        this.users = users;
        this.transaction = transaction;
    }

    public List<DriveFile> files(String entraOid) {
        return files.findByUserEntraOidOrderByName(entraOid);
    }

    /** The position is saved last: after a crash the same changes are read again, and finished files are skipped. */
    public void sync(String entraOid) {
        User user = users.findByEntraOid(entraOid).orElseThrow();
        String position = states.findById(user.getId()).map(SyncState::getOnedriveDelta).orElse(null);
        DriveChanges changes = drive.changes(entraOid, position);
        Map<String, DriveItem> latest = new LinkedHashMap<>(); // one file can be listed several times
        changes.items().forEach(item -> latest.put(item.id(), item));
        latest.values().forEach(item -> apply(user, item));
        savePosition(entraOid, changes.deltaLink());
    }

    private void apply(User user, DriveItem item) {
        Optional<DriveFile> known = files.findByIdAndUserEntraOid(item.id(), user.getEntraOid());
        if (item.deleted()) {
            known.ifPresent(files::delete);
        } else if (known.isEmpty() ? isRecent(item) : !known.get().isRead()) {
            DriveFile file = known.orElseGet(() -> new DriveFile(item.id(), user, item.name(), item.webUrl()));
            analyse(user, item, file);
            files.save(file);
        }
    }

    private static boolean isRecent(DriveItem item) {
        return item.modifiedAt() == null || item.modifiedAt().isAfter(OffsetDateTime.now().minus(RECENT));
    }

    private void analyse(User user, DriveItem item, DriveFile file) {
        String extension = Optional.ofNullable(StringUtils.getFilenameExtension(item.name()))
                .orElse("unknown").toLowerCase(Locale.ROOT);
        if (!READABLE.contains(extension)) {
            file.notRead(extension, extension + " files are not read yet");
        } else if (item.size() > MAX_BYTES) {
            file.notRead(extension, "file is larger than 2 MB");
        } else {
            try {
                FileSummary summary = analyzer.summarizeFile(item.name(),
                        drive.content(user.getEntraOid(), item.id()));
                file.analysed(summary.type(), summary.summary());
            } catch (FileUnavailableException | AiException e) {
                log.warn("File {} was not analysed", item.id(), e);
                file.notRead(extension, e instanceof AiException ? "the AI did not answer" : "download failed");
            }
        }
    }

    private void savePosition(String entraOid, String deltaLink) {
        transaction.executeWithoutResult(status -> {
            User user = users.findByEntraOid(entraOid).orElseThrow();
            SyncState state = states.findById(user.getId()).orElseGet(() -> new SyncState(user));
            state.setOnedriveDelta(deltaLink);
            states.save(state);
        });
    }
}
