package com.intermond.domain;

import java.util.List;

/** A folder in the Zeron menu, holding other folders or reports. */
public record ZeronGroup(String name, List<ZeronGroup> groups, List<String> reports) {
}
