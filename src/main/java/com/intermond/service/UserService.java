package com.intermond.service;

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

    /** Registers a first-time user, or updates the name of a returning one. The first user is a manager. */
    @Transactional
    public User recordSignIn(String entraOid, String displayName) {
        Assert.hasText(entraOid, "Entra object id is required");
        Assert.hasText(displayName, "Display name is required");
        User user = users.findByEntraOid(entraOid).orElseGet(() -> {
            User created = new User(entraOid, displayName);
            created.setManager(users.count() == 0);
            return created;
        });
        user.rename(displayName);
        return users.save(user);
    }

    public boolean isManager(String entraOid) {
        return users.findByEntraOid(entraOid).map(User::isManager).orElse(false);
    }

    public void requireManager(String entraOid) {
        if (!isManager(entraOid)) {
            throw new RefusedException("Only a manager can do this.");
        }
    }
}
