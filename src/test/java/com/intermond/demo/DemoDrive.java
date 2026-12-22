package com.intermond.demo;

import com.intermond.domain.DriveChanges;
import com.intermond.domain.DriveItem;
import com.intermond.port.DriveClient;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.IntStream;

/** A few invented files, listed once. */
class DemoDrive implements DriveClient {

    private static final List<String> NAMES = List.of("CMR 4711.pdf", "Price list 2027.csv",
            "Договор за превоз.pdf", "Photo of the damaged pallet.heic",
            "a_very_long_file_name_without_any_spaces_that_does_not_fit_on_a_phone_screen_at_all_v2_final.txt");

    @Override
    public DriveChanges changes(String entraOid, String deltaLink) {
        OffsetDateTime now = OffsetDateTime.now();
        return new DriveChanges(deltaLink != null ? List.of() : IntStream.range(0, NAMES.size())
                .mapToObj(i -> new DriveItem("file-" + i, NAMES.get(i), "https://example.com/file-" + i, 2048, now, false))
                .toList(), "demo-delta");
    }

    @Override
    public byte[] content(String entraOid, String itemId) {
        return "demo".getBytes(StandardCharsets.UTF_8);
    }
}
