package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.domain.Role;
import com.intermond.domain.User;
import com.intermond.repository.SettingRepository;
import com.intermond.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TeamServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final SettingRepository settings = mock(SettingRepository.class);
    private final UserService userService = new UserService(users);
    private final TeamService team = new TeamService(users, settings, userService);

    @BeforeEach
    void saveReturnsItsArgument() {
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void firstUserIsAppManager_andTheNextOneIsEmployee() {
        when(users.findByEntraOid(any())).thenReturn(Optional.empty());
        when(users.count()).thenReturn(0L);
        User first = userService.recordSignIn("oid-first", "First");

        when(users.count()).thenReturn(1L);
        User second = userService.recordSignIn("oid-second", "Second");

        assertThat(first.getRole()).isEqualTo(Role.APP_MANAGER);
        assertThat(second.getRole()).isEqualTo(Role.EMPLOYEE);
    }

    @Test
    void appManager_givesARole() {
        account("oid-app", Role.APP_MANAGER);
        User target = account("oid-staff", Role.EMPLOYEE);
        when(users.findById(7)).thenReturn(Optional.of(target));

        team.setRole("oid-app", 7, Role.CLIENT_ADMIN);

        assertThat(target.getRole()).isEqualTo(Role.CLIENT_ADMIN);
        verify(users).save(target);
    }

    @Test
    void appManager_cannotChangeOwnRole() {
        User self = account("oid-app", Role.APP_MANAGER);
        when(users.findById(7)).thenReturn(Optional.of(self));

        assertThatThrownBy(() -> team.setRole("oid-app", 7, Role.EMPLOYEE))
                .isInstanceOf(RefusedException.class)
                .hasMessage("Another app-manager must change your role.");
        assertThat(self.getRole()).isEqualTo(Role.APP_MANAGER);
    }

    @Test
    void clientAdmin_cannotGiveRoles_butCanSetTheTolerance() {
        account("oid-admin", Role.CLIENT_ADMIN);

        assertThatThrownBy(() -> team.setRole("oid-admin", 7, Role.EMPLOYEE))
                .isInstanceOf(RefusedException.class)
                .hasMessage("Only an app-manager can do this.");

        team.setTolerance("oid-admin", 10);
        verify(settings).save(any());
    }

    @Test
    void appManager_canSetTheTolerance() {
        account("oid-app", Role.APP_MANAGER);

        team.setTolerance("oid-app", 10);

        verify(settings).save(any());
    }

    @Test
    void unknownAccount_hasNoRole() {
        when(users.findByEntraOid("oid-ghost")).thenReturn(Optional.empty());

        assertThat(userService.has("oid-ghost", Role.EMPLOYEE)).isFalse();
        assertThatThrownBy(() -> team.setTolerance("oid-ghost", 10)).isInstanceOf(RefusedException.class)
                .hasMessage("Only a client-admin can do this.");
    }

    /** A user with the given role that the repository finds by its Entra id. */
    private User account(String oid, Role role) {
        User user = new User(oid, oid);
        user.setRole(role);
        when(users.findByEntraOid(oid)).thenReturn(Optional.of(user));
        return user;
    }
}
