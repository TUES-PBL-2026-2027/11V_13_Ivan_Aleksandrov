package com.intermond.domain;

import java.util.List;

/** One Zeron report, ready to show. */
public record ZeronTable(String title, List<String> columns, List<List<String>> rows) {
}
