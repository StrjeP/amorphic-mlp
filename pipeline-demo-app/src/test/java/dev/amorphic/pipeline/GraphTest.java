package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Slice 3: the orders and the customers are two branches, and the plan's recipe runs them side by side. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class GraphTest {

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    Planning planning;

    @Autowired
    Evidence evidence;

    @Test
    void thePlanIsAGraphWithTheOrdersAndTheCustomersAsBranches() {
        Planning.Way plan = planning.plan().plan();

        assertThat(plan.waves().get(0)).containsExactlyInAnyOrder("intake-land-orders", "enrichment-pick-customers");
        assertThat(plan.feeds().get("enrichment-join-customers"))
                .isEqualTo(Set.of("cleaning-dedupe", "enrichment-pick-customers"));
        assertThat(plan.feeds().get("cleaning-dedupe")).isEqualTo(Set.of("intake-land-orders"));
        assertThat(plan.waves()).hasSize(4);
    }

    @Test
    void thePlansRecipeRunsTheBranchesSideBySideAndDeliversTheReport() {
        NightlyRuns.RunRecord run = planning.run("2026-12-10");

        assertThat(run.failure()).isNull();
        assertThat(run.plan()).startsWith("pkg:plan/daily-sales-report?hash=");
        assertThat(run.outcome()).isEqualTo("pkg:outcome/daily-sales-report@1.2");
        assertThat(run.waves().get(0)).containsExactlyInAnyOrder("intake-land-orders", "enrichment-pick-customers");
        assertThat(run.passes()).isEqualTo(4);
        assertThat(run.copies()).isEqualTo(3);
        assertThat(run.report()).isNotNull();

        assertThat(evidence.view().planned().runs()).isEqualTo(1);
        assertThat(evidence.view().recipes()).filteredOn(r -> r.plan() != null).singleElement()
                .satisfies(r -> assertThat(r.disagreements()).isEmpty());
        assertThat(List.of(evidence.view().summary())).singleElement().asString()
                .contains("1 run of the planner's plan: 4 passes and 3 copies a run, as the catalogue says.");
    }
}
