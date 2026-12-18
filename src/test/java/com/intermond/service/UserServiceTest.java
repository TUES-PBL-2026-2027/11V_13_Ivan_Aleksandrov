package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.domain.User;
import com.intermond.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final UserService service = new UserService(users);

    @BeforeEach
    void saveReturnsItsArgument() {
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void recordSignIn_createsUser_whenOidIsNew() {
        when(users.findByEntraOid("oid-1")).thenReturn(Optional.empty());

        User user = service.recordSignIn("oid-1", "Ivan");

        assertThat(user.getEntraOid()).isEqualTo("oid-1");
        assertThat(user.getDisplayName()).isEqualTo("Ivan");
    }

    @Test
    void recordSignIn_updatesNameOfExistingUser_insteadOfCreatingAnother() {
        User existing = new User("oid-1", "Old name");
        when(users.findByEntraOid("oid-1")).thenReturn(Optional.of(existing));

        User user = service.recordSignIn("oid-1", "New name");

        assertThat(user).isSameAs(existing);
        assertThat(user.getDisplayName()).isEqualTo("New name");
    }

    @Test
    void recordSignIn_rejectsBlankOid() {
        assertThatIllegalArgumentException().isThrownBy(() -> service.recordSignIn(" ", "Ivan"));
        verify(users, never()).save(any());
    }
}
