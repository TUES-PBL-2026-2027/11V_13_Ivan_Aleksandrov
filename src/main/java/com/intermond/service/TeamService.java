package com.intermond.service;

import com.intermond.domain.Setting;
import com.intermond.domain.User;
import com.intermond.repository.SettingRepository;
import com.intermond.repository.UserRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The people of the company, the managers, and how far a price may be from the target. */
@Service
public class TeamService {

    static final int DEFAULT_TOLERANCE = 5;

    private final UserRepository users;
    private final SettingRepository settings;
    private final UserService userService;

    public TeamService(UserRepository users, SettingRepository settings, UserService userService) {
        this.users = users;
        this.settings = settings;
        this.userService = userService;
    }

    public List<User> all() {
        return users.findAllByOrderByDisplayName();
    }

    /** Percent a price may differ from the target in the bad direction. */
    public int tolerance() {
        return settings.findById(Setting.PRICE_TOLERANCE).map(s -> Integer.parseInt(s.getValue()))
                .orElse(DEFAULT_TOLERANCE);
    }

    @Transactional
    public void setTolerance(String entraOid, int percent) {
        userService.requireManager(entraOid);
        if (percent < 0 || percent > 100) {
            throw new RefusedException("The tolerance must be between 0 and 100 percent.");
        }
        settings.save(new Setting(Setting.PRICE_TOLERANCE, String.valueOf(percent)));
    }

    @Transactional
    public void setManager(String entraOid, int userId, boolean manager) {
        userService.requireManager(entraOid);
        User user = users.findById(userId).orElseThrow(NotFoundException::new);
        if (!manager && user.isManager() && users.countByManagerTrue() <= 1) {
            throw new RefusedException("At least one manager is needed.");
        }
        user.setManager(manager);
        users.save(user);
    }
}
