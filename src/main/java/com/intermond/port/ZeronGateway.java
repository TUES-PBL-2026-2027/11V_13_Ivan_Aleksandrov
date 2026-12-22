package com.intermond.port;

import com.intermond.domain.ZeronGroup;
import com.intermond.domain.ZeronTable;
import java.util.List;

/** Reads reports from the Zeron ERP system. */
public interface ZeronGateway {

    List<ZeronGroup> menu();

    /** Path is the names of the groups and the report, joined with slashes. */
    ZeronTable report(String path);
}
