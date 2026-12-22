package com.intermond;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Keeps the layers apart: pages know only services, and services know only ports. */
class ArchitectureTest {

    @ParameterizedTest
    @CsvSource({"web, infrastructure|repository", "service, infrastructure|web",
            "port, infrastructure|repository|service|web", "domain, infrastructure|repository|service|web|port"})
    void layer_doesNotImportTheLayersItMustNotKnow(String layer, String forbidden) throws IOException {
        try (var files = Files.walk(Path.of("src/main/java/com/intermond", layer))) {
            List<Path> sources = files.filter(file -> file.toString().endsWith(".java")).toList();
            assertThat(sources).isNotEmpty().allSatisfy(source -> assertThat(Files.readAllLines(source))
                    .noneMatch(line -> line.matches("import (static )?com\\.intermond\\.(" + forbidden + ")\\..*")));
        }
    }
}
