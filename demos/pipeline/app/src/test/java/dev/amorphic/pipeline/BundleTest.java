package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.pipeline.data.DatasetStore;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Slice 4: removing duplicates, the join and the sum work row by row in the one app, so the planner fuses them into
 * one pass: Intake's step, then one bundle, 2 passes and 1 copy.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class BundleTest {

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    Planning planning;

    @Autowired
    NightlyRuns runs;

    @Autowired
    DatasetStore store;

    @Test
    void thePlannerFusesThreeTeamsStepsIntoOnePass() {
        Planning.Way plan = planning.plan().plan();

        assertThat(plan.bundles()).singleElement().satisfies(b -> {
            assertThat(b.parts()).containsExactly("cleaning-dedupe", "enrichment-join-customers",
                    "reporting-sum-by-region");
            assertThat(b.address()).startsWith("pkg:bundle/cleaning-dedupe-to-reporting-sum-by-region@1.0?hash=");
            assertThat(b.cost()).isEqualTo(Map.of("passes", 1L));
            // Derived from the parts: the orders Intake landed, the customers and the night go in; the report comes out.
            assertThat(b.requires()).containsOnlyKeys("orders", "customers", "night");
            assertThat(b.requires().get("orders")).isEqualTo("pkg:schema/order-rows@1.0 is complete");
            assertThat(b.ensures()).containsOnlyKeys("report");
        });
        assertThat(plan.cost()).isEqualTo(Map.of("passes", 2L, "copies", 1L));
    }

    @Test
    void theBundleReadsTheOrdersOnceStagesNothingAndDeliversTheSameReport() {
        NightlyRuns.RunRecord teams = runs.run("2026-12-10");
        var teamsReport = store.read(teams.report()).table();

        NightlyRuns.RunRecord planned = planning.run("2026-12-10");

        assertThat(planned.failure()).isNull();
        assertThat(planned.bundles()).singleElement().satisfies(b -> {
            assertThat(b.parts()).containsExactly("cleaning-dedupe", "enrichment-join-customers",
                    "reporting-sum-by-region");
            assertThat(b.passes()).isEqualTo(1);
            assertThat(b.copies()).isZero();
            assertThat(b.asCatalogued()).isTrue();
        });
        // Only the first part reads the orders; nothing is staged between the parts.
        assertThat(planned.steps()).filteredOn(s -> s.bundle() != null)
                .extracting(NightlyRuns.StepRecord::step, NightlyRuns.StepRecord::passes, NightlyRuns.StepRecord::staged)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("cleaning-dedupe", 1, null),
                        org.assertj.core.groups.Tuple.tuple("enrichment-join-customers", 0, null),
                        org.assertj.core.groups.Tuple.tuple("reporting-sum-by-region", 0, null));
        assertThat(List.of(planned.passes(), planned.copies())).containsExactly(2, 1);
        assertThat(store.read(planned.report()).table()).isEqualTo(teamsReport);
    }
}
