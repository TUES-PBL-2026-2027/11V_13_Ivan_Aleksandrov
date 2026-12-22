package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.domain.DriveChanges;
import com.intermond.domain.DriveFile;
import com.intermond.domain.DriveItem;
import com.intermond.domain.FileSummary;
import com.intermond.domain.User;
import com.intermond.port.AiAnalyzer;
import com.intermond.port.AiException;
import com.intermond.port.DriveClient;
import com.intermond.port.FileUnavailableException;
import com.intermond.port.NotSignedInException;
import com.intermond.repository.DriveFileRepository;
import com.intermond.repository.SyncStateRepository;
import com.intermond.repository.UserRepository;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

class FileSyncServiceTest {

    private final DriveClient drive = mock(DriveClient.class);
    private final AiAnalyzer analyzer = mock(AiAnalyzer.class);
    private final DriveFileRepository files = mock(DriveFileRepository.class);
    private final SyncStateRepository states = mock(SyncStateRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final Map<String, DriveFile> saved = new HashMap<>();
    private final FileSyncService service = new FileSyncService(drive, analyzer, files, states, users,
            TransactionOperations.withoutTransaction());

    @BeforeEach
    void setUp() {
        when(users.findByEntraOid("oid")).thenReturn(Optional.of(new User("oid", "Ivan")));
        when(files.findByIdAndUserEntraOid(any(), eq("oid")))
                .thenAnswer(call -> Optional.ofNullable(saved.get(call.<String>getArgument(0))));
        when(files.save(any())).thenAnswer(call -> {
            DriveFile file = call.getArgument(0);
            saved.put(file.getId(), file);
            return file;
        });
        when(analyzer.summarizeFile(any(), any())).thenReturn(new FileSummary("invoice", "An invoice."));
    }

    @Test
    void unreadableFiles_areListedWithTheReason_withoutAModelCall() {
        changes(item("photo", "a.JPG", 10, 0), item("big", "b.pdf", FileSyncService.MAX_BYTES + 1, 0),
                item("bare", "README", 10, 0));

        service.sync("oid");

        assertThat(saved.get("photo").getSummary()).isEqualTo("Not read: jpg files are not read yet");
        assertThat(saved.get("big").getSummary()).isEqualTo("Not read: file is larger than 2 MB");
        assertThat(saved.get("bare").getType()).isEqualTo("unknown");
        verify(analyzer, never()).summarizeFile(any(), any());
        verify(drive, never()).content(any(), any());
    }

    @Test
    void oldFiles_areSkipped_andFilesListedTwiceOrReadBeforeAreAnalysedOnce() {
        changes(item("old", "old.pdf", 10, 30), item("new", "new.pdf", 10, 0), item("new", "new.pdf", 10, 0));

        service.sync("oid");
        service.sync("oid");

        assertThat(saved).containsOnlyKeys("new");
        verify(analyzer, times(1)).summarizeFile(any(), any());
    }

    @Test
    void oneFailedFile_doesNotStopTheOthers_andIsReadWhenItChanges() {
        changes(item("gone", "gone.pdf", 10, 0), item("refused", "refused.pdf", 10, 0), item("ok", "ok.pdf", 10, 0));
        when(drive.content("oid", "gone")).thenThrow(new FileUnavailableException(null));
        when(analyzer.summarizeFile(eq("refused.pdf"), any())).thenThrow(new AiException("refused"))
                .thenReturn(new FileSummary("report", "Fine now."));

        service.sync("oid");
        assertThat(saved.get("gone").getSummary()).isEqualTo("Not read: download failed");
        assertThat(saved.get("refused").isRead()).isFalse();
        assertThat(saved.get("ok").isRead()).isTrue();

        service.sync("oid");
        assertThat(saved.get("refused").getSummary()).isEqualTo("Fine now.");
    }

    @Test
    void interruptedSync_doesNotSaveThePosition() {
        changes(item("f", "f.pdf", 10, 0));
        when(drive.content(any(), any())).thenThrow(new NotSignedInException(null));

        assertThatThrownBy(() -> service.sync("oid")).isInstanceOf(NotSignedInException.class);

        verify(states, never()).save(any());
    }

    private void changes(DriveItem... items) {
        when(drive.changes(eq("oid"), any())).thenReturn(new DriveChanges(List.of(items), "next"));
    }

    private static DriveItem item(String id, String name, long size, int ageInDays) {
        return new DriveItem(id, name, "https://drive.test/" + id, size,
                OffsetDateTime.now().minusDays(ageInDays), false);
    }
}
