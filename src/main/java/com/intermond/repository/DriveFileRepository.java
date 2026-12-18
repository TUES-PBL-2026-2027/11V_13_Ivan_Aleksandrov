package com.intermond.repository;

import com.intermond.domain.DriveFile;
import com.intermond.domain.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface DriveFileRepository extends Repository<DriveFile, String> {

    Optional<DriveFile> findById(String id);

    List<DriveFile> findByUserOrderBySource(User user);

    DriveFile save(DriveFile file);

    void delete(DriveFile file);
}
