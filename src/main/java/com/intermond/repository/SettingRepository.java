package com.intermond.repository;

import com.intermond.domain.Setting;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface SettingRepository extends Repository<Setting, String> {

    Optional<Setting> findById(String key);

    Setting save(Setting setting);
}
