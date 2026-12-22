package com.intermond.service;

import com.intermond.domain.Company;
import com.intermond.domain.MailContext;
import com.intermond.domain.Setting;
import com.intermond.repository.CompanyRepository;
import com.intermond.repository.SettingRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** Our own company name and the companies we do business with. */
@Service
public class CompanyService {

    private final CompanyRepository companies;
    private final SettingRepository settings;

    public CompanyService(CompanyRepository companies, SettingRepository settings) {
        this.companies = companies;
        this.settings = settings;
    }

    public Optional<String> ourCompany() {
        return settings.findById(Setting.OUR_COMPANY).map(Setting::getValue);
    }

    public void setOurCompany(String name) {
        if (StringUtils.hasText(name)) {
            settings.save(new Setting(Setting.OUR_COMPANY, name.strip()));
        }
    }

    public MailContext mailContext() {
        return new MailContext(ourCompany().orElse(null),
                companies.findAllByOrderByName().stream().map(Company::getName).toList());
    }

    public boolean isKnown(String name) {
        return companies.findByNameIgnoreCase(name.strip()).isPresent();
    }

    /** Finds the company, or registers it, under newName if one was given. */
    @Transactional
    public Company findOrRegister(String name, String newName) {
        String register = StringUtils.hasText(newName) ? newName.strip() : name.strip();
        return companies.findByNameIgnoreCase(name.strip())
                .or(() -> companies.findByNameIgnoreCase(register))
                .orElseGet(() -> companies.save(new Company(register)));
    }
}
