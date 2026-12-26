package com.intermond.repository;

import com.intermond.domain.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface UserRepository extends Repository<User, Integer> {

    Optional<User> findByEntraOid(String entraOid);

    Optional<User> findById(Integer id);

    List<User> findAll();

    List<User> findAllByOrderByDisplayName();

    long count();

    long countByManagerTrue();

    User save(User user);
}
