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
        assertEquals(List.of(), wrong(services.cases()));
    }

    @Test
    void aDaysRequestsAreAllAnsweredRight() throws IOException {
        List<Services.Sent> sent = services.day(LocalDate.of(2027, 3, 1));
        assertEquals(List.of(), wrong(sent));
        assertEquals(296, sent.stream().mapToInt(Services.Sent::requests).sum());
    }

    @Test
    void aBuildHoldsItsOwnLibrariesAndThoseTheyUse() throws IOException {
        assertEquals(List.of("labelkit-1.0", "tidy-dates-1.4"), services.service("labels").contains());
        assertEquals(List.of("tidy-dates-1.4"), services.service("returns").contains());
        assertEquals(List.of(), services.service("stock-count").contains());
    }

    @Test
    void oneBuildCannotSeeAnother() throws IOException {
        ClassLoader count = Builds.load(List.of(builds.resolve("stock-count/stock-count.jar")));
        assertThrows(ClassNotFoundException.class, () -> count.loadClass("tidy.Dates"));
        assertThrows(ClassNotFoundException.class, () -> count.loadClass("returns.Returns"));
    }

    @Test
    void theSameSourceGivesTheSameBytes(@TempDir Path again) throws IOException {
        for (Path jar : new Builds(ENV, again).build("labels", List.of("labelkit@1.0"))) {
            assertEquals(-1, Files.mismatch(jar, builds.resolve("labels").resolve(jar.getFileName())));
        }
    }

    private static List<Services.Wrong> wrong(List<Services.Sent> sent) {
        return sent.stream().flatMap(s -> s.wrong().stream()).toList();
    }
}
