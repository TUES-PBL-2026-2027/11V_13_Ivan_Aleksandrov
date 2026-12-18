package com.intermond.repository;

import com.intermond.domain.Company;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface CompanyRepository extends Repository<Company, Integer> {

    List<Company> findAllByOrderByName();

    Optional<Company> findByNameIgnoreCase(String name);

    Company save(Company company);
}
