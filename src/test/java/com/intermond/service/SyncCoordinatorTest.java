package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.intermond.service.SyncCoordinator.Type;
import org.junit.jupiter.api.Test;

class SyncCoordinatorTest {

    private final MailSyncService mailSync = mock(MailSyncService.class);
    private final FileSyncService fileSync = mock(FileSyncService.class);
    private final SyncCoordinator coordinator = new SyncCoordinator(mailSync, fileSync, Runnable::run);

    @Test
    void requestsDuringASync_causeExactlyOneMoreRun() {
        doAnswer(call -> {
            assertThat(coordinator.isRunning(Type.MAIL, "oid")).isTrue();
            coordinator.requestMailSync("oid", 20);
            coordinator.requestMailSync("oid", 10);
            return null;
        }).when(mailSync).sync("oid", 10);

        coordinator.requestMailSync("oid", 10);

        verify(mailSync, times(1)).sync("oid", 10);
        verify(mailSync, times(1)).sync("oid", 20);
        assertThat(coordinator.isRunning(Type.MAIL, "oid")).isFalse();
    }

    @Test
    void fileSync_mayRunDuringAMailSync() {
        doAnswer(call -> {
            coordinator.requestFileSync("oid");
            verify(fileSync).sync("oid");
            return null;
        }).when(mailSync).sync("oid", 10);

        coordinator.requestMailSync("oid", 10);

        assertThat(coordinator.hasFailed(Type.MAIL, "oid")).isFalse();
    }

    @Test
    void failedSync_doesNotBlockTheNextOne() {
        doThrow(new IllegalStateException("Graph is down")).doNothing().when(mailSync).sync("oid", 10);

        coordinator.requestMailSync("oid", 10);
        assertThat(coordinator.hasFailed(Type.MAIL, "oid")).isTrue();
        assertThat(coordinator.hasFailed(Type.FILES, "oid")).isFalse();

        coordinator.requestMailSync("oid", 10);
        assertThat(coordinator.hasFailed(Type.MAIL, "oid")).isFalse();
        verify(mailSync, times(2)).sync("oid", 10);
    }
}
