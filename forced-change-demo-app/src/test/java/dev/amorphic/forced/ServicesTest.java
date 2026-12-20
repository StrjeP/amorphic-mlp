package dev.amorphic.forced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServicesTest {

    private static final Path ENV = Path.of(System.getProperty("forced.env"));

    @TempDir
    static Path builds;

    private static Services services;

    @BeforeAll
    static void start() throws IOException {
        services = Services.start(ENV, builds);
    }

    @Test
    void everyRecordedCaseIsRight() throws IOException {
        assertEquals(List.of(), wrong(services.cases(new Cases(ENV, builds))));
    }

    @Test
    void aDaysRequestsAreAllAnsweredRight() throws IOException {
        List<Services.Sent> sent = services.day(LocalDate.of(2027, 3, 1));
        assertEquals(List.of(), wrong(sent));
        assertEquals(296, sent.stream().mapToInt(Services.Sent::requests).sum());
    }

    @Test
    void aBuildHoldsItsOwnLibrariesAndThoseTheyUse() throws IOException {
        assertEquals(List.of("labelkit@1.0", "tidy-dates@1.4"), contents("labels"));
        assertEquals(List.of("tidy-dates@1.4"), contents("returns"));
        assertEquals(List.of(), contents("stock-count"));
    }

    @Test
    void theNoticeIsAboutFiveRunningBuildsOneThroughASupplier() throws IOException {
        Notices.Found found = new Notices(ENV.resolve("notices"), services).find("long-dates");

        assertEquals(List.of("checkout", "delivery", "gift-cards", "returns", "labels"),
                found.contain().stream().map(Notices.Containing::service).toList());
        assertEquals(List.of("stock-count"), found.clear());
        assertEquals(List.of(new Notices.Step("labelkit 1.0", "LabelKit Ltd"), new Notices.Step("tidy-dates 1.4", "tidy")),
                found.contain().get(4).way());
    }

    private static List<String> contents(String service) {
        return services.service(service).build().contains().stream()
                .map(part -> part.address().name() + "@" + part.address().version().orElseThrow())
                .sorted()
                .toList();
    }

    @Test
    void oneBuildCannotSeeAnother() throws IOException {
        ClassLoader count = Builds.load(List.of(builds.resolve("stock-count/stock-count.jar")));
        assertThrows(ClassNotFoundException.class, () -> count.loadClass("tidy.Dates"));
        assertThrows(ClassNotFoundException.class, () -> count.loadClass("returns.Returns"));
    }

    @Test
    void theSameSourceGivesTheSameBytes(@TempDir Path again) throws IOException {
        for (Path jar : new Builds(ENV, again).build("labels", "1.0", List.of("labelkit@1.0"), ENV.resolve("services/labels/src"), "labels")) {
            assertEquals(-1, Files.mismatch(jar, builds.resolve("labels").resolve(jar.getFileName())));
        }
    }

    private static List<Services.Wrong> wrong(List<Services.Sent> sent) {
        return sent.stream().flatMap(s -> s.wrong().stream()).toList();
    }
}
