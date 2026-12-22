package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.domain.MailMessage;
import com.intermond.domain.MailText;
import com.intermond.port.MailClient;
import com.intermond.repository.EmailRepository;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class InboxServiceTest {

    @Test
    void emailOutsideAConversation_opensWithoutLookingForReplies() {
        MailClient mailbox = mock(MailClient.class);
        when(mailbox.message("oid", "m1")).thenReturn(
                new MailMessage("m1", null, OffsetDateTime.now(), new MailText("Offer", "hello")));

        assertThat(new InboxService(mock(EmailRepository.class), mailbox).open("oid", "m1").replies()).isEmpty();
        verify(mailbox, never()).replies(any(), any());
    }
}
