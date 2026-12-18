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

    /** Registers a first-time user, or updates the name of a returning one (names can change in Entra). */
    @Transactional
    public User recordSignIn(String entraOid, String displayName) {
        Assert.hasText(entraOid, "Entra object id is required");
        Assert.hasText(displayName, "Display name is required");
        User user = users.findByEntraOid(entraOid).orElseGet(() -> new User(entraOid, displayName));
        user.rename(displayName);
        return users.save(user);
    }
}
