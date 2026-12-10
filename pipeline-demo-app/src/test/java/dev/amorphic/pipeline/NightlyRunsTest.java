package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The current pipeline, run on the sample night: the report it publishes, and what the run cost. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class NightlyRunsTest {

    static final String NIGHT = "2026-12-10";

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    NightlyRuns runs;

    static Path env() {
        return Path.of(System.getProperty("pipeline.env"));
    }

    @Test
    void theCurrentPipelineMakesEightPassesAndThreeCopies() {
        NightlyRuns.RunRecord run = runs.run(NIGHT);

        assertThat(run.failure()).isNull();
        assertThat(run.outcome()).isEqualTo("pkg:outcome/daily-sales-report@1.1");
        assertThat(run.plan()).as("written by hand, not planned").isNull();
        assertThat(run.passes()).isEqualTo(8);
        assertThat(run.copies()).isEqualTo(3);
        assertThat(run.steps()).extracting(NightlyRuns.StepRecord::owner).containsExactly(
                "intake", "enrichment", "cleaning", "cleaning", "enrichment", "enrichment", "reporting", "reporting",
                "reporting");
        assertThat(run.waves().get(0)).as("the customers are picked beside the orders landing")
                .containsExactly("intake", "enrichment-customers");
        assertThat(run.steps()).filteredOn(s -> s.copies() == 1).extracting(NightlyRuns.StepRecord::staged)
                .containsExactly("staging/intake/2026-12-10/orders.csv", "staging/cleaning/2026-12-10/orders.csv",
                        "staging/enrichment/2026-12-10/orders.csv");
        assertThat(records.resolve("store/staging/enrichment/2026-12-10/orders.csv")).exists();
        assertThat(runs.runs()).contains(run);
    }

    @Test
    void theReportSumsEachOrderOnceByRegion() throws IOException {
        NightlyRuns.RunRecord run = runs.run(NIGHT);

        // What the report should say, worked out here from the shops' files and the customers.
        Map<String, String> regions = new HashMap<>();
        Files.readAllLines(env().resolve("data/customers.csv")).stream().skip(1)
                .map(l -> l.split(",")).forEach(c -> regions.put(c[0], c[1]));
        Map<String, String[]> orders = new HashMap<>();
        try (Stream<Path> files = Files.list(env().resolve("data/shops/" + NIGHT))) {
            for (Path f : files.toList()) {
                Files.readAllLines(f).stream().skip(1).map(l -> l.split(",")).forEach(o -> orders.put(o[0], o));
            }
        }
        Map<String, BigDecimal> expected = new HashMap<>();
        orders.values().forEach(o -> expected.merge(regions.get(o[2]), new BigDecimal(o[4]), BigDecimal::add));

        List<String> report = Files.readAllLines(records.resolve("store").resolve(run.report()));
        assertThat(report.get(0)).isEqualTo("day,region,orders,sales");
        Map<String, BigDecimal> reported = new HashMap<>();
        report.stream().skip(1).map(l -> l.split(",")).forEach(r -> reported.put(r[1], new BigDecimal(r[3])));
        assertThat(reported).isEqualTo(expected);
        assertThat(run.regions()).isEqualTo(expected.size());

        NightlyRuns.StepRecord dedupe = run.steps().stream().filter(s -> s.step().equals("cleaning-dedupe"))
                .findFirst().orElseThrow();
        assertThat(dedupe.rowsRead() - dedupe.rowsWritten()).as("the re-sent orders removed").isEqualTo(60);
    }

    @Test
    void aNightWithNoFilesStopsAtIntake() {
        NightlyRuns.RunRecord run = runs.run("2026-01-01");

        assertThat(run.failure()).startsWith("step 'intake'").contains("nothing has landed");
        assertThat(run.report()).isNull();
        assertThat(run.passes()).isZero();
    }
}
