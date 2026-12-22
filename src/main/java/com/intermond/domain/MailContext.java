package com.intermond.domain;

import java.util.List;

/** What we already know when reading an email: our own name (null until set) and the companies on file. */
public record MailContext(String ourCompany, List<String> knownCompanies) {
}
