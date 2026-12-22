package com.intermond.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intermond.domain.Company;
import com.intermond.repository.CompanyRepository;
import com.intermond.repository.SettingRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CompanyServiceTest {

    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final SettingRepository settings = mock(SettingRepository.class);
    private final CompanyService service = new CompanyService(companies, settings);
    private final Company acme = new Company("Acme");

    @BeforeEach
    void acmeIsKnown() {
        when(companies.findByNameIgnoreCase("Acme")).thenReturn(Optional.of(acme));
        when(companies.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @ParameterizedTest
    @CsvSource({"' Acme ', ", "Acme, Something else", "Acmee, ' Acme '"})
    void knownCompany_isReused_whicheverFieldNamesIt(String name, String newName) {
        assertThat(service.findOrRegister(name, newName)).isSameAs(acme);
        verify(companies, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource({"Bolt, ' Bolt Ltd ', Bolt Ltd", "' Bolt ', ' ', Bolt", "Bolt, , Bolt"})
    void unknownCompany_isRegisteredUnderTheEditedName_ifThereIsOne(String name, String newName, String registered) {
        assertThat(service.findOrRegister(name, newName).getName()).isEqualTo(registered);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void blankName_doesNotReplaceOurCompany(String name) {
        service.setOurCompany(name);

        verify(settings, never()).save(any());
    }

    @Test
    void isKnown_ignoresSurroundingSpaces_andAnEmptyNameIsUnknown() {
        assertThat(service.isKnown(" Acme ")).isTrue();
        assertThat(service.isKnown("")).isFalse();
    }
}
