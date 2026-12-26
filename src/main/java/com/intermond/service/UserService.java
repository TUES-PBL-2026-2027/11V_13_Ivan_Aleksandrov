package com.intermond.service;

import com.intermond.domain.Role;
import com.intermond.domain.User;
import com.intermond.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

@Service
public class UserService {

    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    /** Registers a first-time user, or updates the name of a returning one. The first user is an app-manager. */
    @Transactional
    public User recordSignIn(String entraOid, String displayName) {
        Assert.hasText(entraOid, "Entra object id is required");
        Assert.hasText(displayName, "Display name is required");
        User user = users.findByEntraOid(entraOid).orElseGet(() -> {
            User created = new User(entraOid, displayName);
            created.setRole(users.count() == 0 ? Role.APP_MANAGER : Role.EMPLOYEE);
            return created;
        });
        user.rename(displayName);
        return users.save(user);
    }

    public boolean has(String entraOid, Role role) {
        return users.findByEntraOid(entraOid).map(u -> u.getRole().includes(role)).orElse(false);
    }

    public void require(String entraOid, Role role) {
        if (!has(entraOid, role)) {
            throw new RefusedException(role == Role.APP_MANAGER
                    ? "Only an app-manager can do this."
                    : "Only a client-admin can do this.");
        }
    }
}
