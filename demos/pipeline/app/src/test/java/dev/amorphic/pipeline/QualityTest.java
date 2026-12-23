package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import dev.amorphic.envelope.Quality;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Slice 5: every run's report carries what each step measured, and a check that fails shows on the run it failed. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class QualityTest {

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    NightlyRuns runs;

    @Autowired
    Planning planning;

    @Test
    void theReportCarriesWhatEachStepMeasured() {
        NightlyRuns.RunRecord run = runs.run("2026-12-10");

        assertThat(run.failure()).isNull();
        assertThat(run.quality()).allMatch(Quality.Fact::held);
        assertThat(run.quality()).extracting(Quality.Fact::step, Quality.Fact::condition).containsExactlyInAnyOrder(
                tuple("intake", "complete"),
                tuple("cleaning-check", "complete"),
                tuple("cleaning-dedupe", "deduplicated"),
                tuple("enrichment-check", "deduplicated"),
                tuple("reporting-check-fields", "complete"),
                tuple("reporting-check-duplicates", "deduplicated"),
                tuple("reporting-sum", "complete"));
        // Each fact names the data it was measured on, and who measured it.
        assertThat(run.quality()).filteredOn(f -> f.step().equals("cleaning-dedupe")).singleElement().satisfies(f -> {
            assertThat(f.dataset()).isEqualTo("staging/cleaning/2026-12-10/orders.csv");
            assertThat(f.measured()).containsEntry("rows_checked", 2054L).containsEntry("duplicates_removed", 60L);
            assertThat(f.instance()).isNotBlank();
        });
        assertThat(run.quality()).filteredOn(f -> f.step().equals("reporting-sum")).singleElement()
                .satisfies(f -> assertThat(f.dataset()).isEqualTo(run.report()));
    }

    @Test
    void aCheckThatFailsShowsOnTheRunItFailed() {
        NightlyRuns.RunRecord run = runs.run("2026-12-11");

        assertThat(run.failure()).contains("fail the field check");
        assertThat(run.quality()).singleElement().satisfies(f -> {
            assertThat(f.held()).isFalse();
            assertThat(f.step()).isEqualTo("intake");
            assertThat(f.dataset()).isEqualTo("shops/2026-12-11/norwich.csv");
            assertThat(f.measured()).containsEntry("rows_rejected", 3L);
        });
    }

    @Test
    void factsMeasuredInsideAPassNameThePass() {
        NightlyRuns.RunRecord run = planning.run("2026-12-10");

        assertThat(run.quality()).extracting(Quality.Fact::step, Quality.Fact::dataset).contains(
                tuple("cleaning-dedupe", "pass:cleaning/2026-12-10/orders"),
                tuple("reporting-sum-by-region", run.report()));
        assertThat(run.quality()).allMatch(Quality.Fact::held);
    }
}
