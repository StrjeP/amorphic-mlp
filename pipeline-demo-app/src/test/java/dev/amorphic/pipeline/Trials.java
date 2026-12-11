package dev.amorphic.pipeline;

import dev.amorphic.catalogue.FileCatalogue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

/** Puts the planner's recipe on trial in shadow, as {@code ./demo shadow} does, for the governance tests. */
final class Trials {

    static final List<String> OWNERS = List.of("intake", "cleaning", "enrichment", "reporting");

    private Trials() {}

    static void onTrial(Planning planning, Path records, FileCatalogue workshop) throws IOException {
        planning.add();
        Files.writeString(records.resolve("workshop.yaml"), """

                  - entry: pkg:outcome/daily-sales-report@1.2
                    visibility: { stage: shadow }
                    expectation:
                      quality: [complete, deduplicated]
                      deadline: { chase: "06:00", give-up: "07:00" }
                      happy: [promote]
                      unhappy: [tell-owners, hold]
                      match: { runs: 7 }
                """, StandardOpenOption.APPEND);
        workshop.check();
    }

    /** The nights from {@code from} to {@code to}, both included. */
    static List<String> nights(String from, String to) {
        return java.time.LocalDate.parse(from).datesUntil(java.time.LocalDate.parse(to).plusDays(1))
                .map(Object::toString).toList();
    }
}
