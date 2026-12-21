package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Act 2, slice 5: a night was never run, so nothing is sent, the site is told it is late, and it goes once it can. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class PopularityLateTest {

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    NightlyRuns runs;
    @Autowired
    Books books;
    @Autowired
    Promises promises;

    private static List<String> posted() throws IOException {
        Path to = records.resolve("post/wellthumbed/to");
        if (!Files.exists(to)) {
            return List.of();
        }
        try (Stream<Path> all = Files.list(to)) {
            return all.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void halfAMonthIsNeverSentAndTheSiteIsToldItIsLate() throws IOException {
        for (int d = 1; d <= 28; d++) {
            if (d != 27) {
                runs.run("2027-02-%02d".formatted(d));
            }
        }
        books.start();
        promises.start();
        assertThat(promises.failure()).isNull();

        Popularity.View view = promises.agreeToPopularity("sam");
        assertThat(view.missing()).containsExactly("2027-02-27");
        assertThat(view.state()).as("nobody can say when that night will be here").isEqualTo("in_danger");
        assertThat(posted()).isEmpty();

        promises.mornings("2027-03-04");
        assertThat(promises.failure()).isNull();
        assertThat(promises.popularity().state()).isEqualTo("breached");
        assertThat(posted()).containsExactly("2027-03-03-late-2027-02.txt");
        assertThat(promises.view(null).mornings().getLast().noticed()).singleElement()
                .isEqualTo("February's popular books, for Wednesday 3 March: not done, so we are late");

        runs.run("2027-02-27");
        promises.mornings("2027-03-05");
        assertThat(promises.popularity().sent()).isEqualTo("2027-03-05");
        assertThat(promises.popularity().state()).as("it went, and it was late").isEqualTo("breached");
        assertThat(posted()).containsExactly("2027-03-03-late-2027-02.txt", "2027-03-05-popular-titles-2027-02.csv");

        promises.agreeToPopularity("sam");
        assertThat(posted()).hasSize(2);
    }
}
