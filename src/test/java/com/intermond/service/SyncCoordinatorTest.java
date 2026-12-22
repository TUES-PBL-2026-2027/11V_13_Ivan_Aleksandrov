package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

class SyncCoordinatorTest {

    private final MailSyncService mailSync = mock(MailSyncService.class);
    private final SyncCoordinator coordinator = new SyncCoordinator(mailSync, Runnable::run);

    @Test
    void requestsDuringASync_causeExactlyOneMoreRun() {
        doAnswer(call -> {
            assertThat(coordinator.isRunning("oid")).isTrue();
            coordinator.requestMailSync("oid");
            coordinator.requestMailSync("oid");
            return null;
        }).doNothing().when(mailSync).sync("oid");

        coordinator.requestMailSync("oid");

        verify(mailSync, times(2)).sync("oid");
        assertThat(coordinator.isRunning("oid")).isFalse();
    }

    @Test
    void failedSync_doesNotBlockTheNextOne() {
        doThrow(new IllegalStateException("Graph is down")).doNothing().when(mailSync).sync("oid");

        coordinator.requestMailSync("oid");
        coordinator.requestMailSync("oid");

        verify(mailSync, times(2)).sync("oid");
    }
}
