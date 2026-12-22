package com.intermond.repository;

import com.intermond.domain.DriveFile;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface DriveFileRepository extends Repository<DriveFile, String> {

    Optional<DriveFile> findByIdAndUserEntraOid(String id, String entraOid);

    List<DriveFile> findByUserEntraOidOrderByName(String entraOid);

    DriveFile save(DriveFile file);

    void delete(DriveFile file);
}
