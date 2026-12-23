package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Slice 2: the planner's plan is cheaper by the catalogue's costs, and the evidence shows both. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class CostTest {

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
    Evidence evidence;

    @Test
    void thePlannersPlanMakesAQuarterOfThePassesOfTheRecipeTheTeamsRun() {
        Planning.View view = planning.plan();

        assertThat(view.weigh()).containsExactly("passes", "copies");
        assertThat(view.plan().steps()).extracting(Planning.StepView::step).containsExactlyInAnyOrder(
                "intake-land-orders", "enrichment-pick-customers", "cleaning-dedupe", "enrichment-join-customers",
                "reporting-sum-by-region");
        assertThat(view.plan().steps()).extracting(Planning.StepView::kind)
                .containsOnly("transform");
        assertThat(view.plan().cost()).isEqualTo(Map.of("passes", 2L, "copies", 1L));
        assertThat(view.recipe().cost()).isEqualTo(Map.of("passes", 8L, "copies", 3L));
        assertThat(view.cheaper()).isTrue();
        assertThat(view.summary()).isEqualTo("The planner's plan: 2 passes and 1 copy, in 5 steps, three of them in"
                + " one pass."
                + " The recipe the teams run: 8 passes and 3 copies, in 9 steps.");
    }

    @Test
    void theEvidenceShowsWhatRunsDidBesideWhatTheCatalogueSaysAndThePlan() {
        NightlyRuns.RunRecord run = runs.run("2026-12-10");
        assertThat(run.steps()).allMatch(NightlyRuns.StepRecord::asCatalogued);

        Evidence.View view = evidence.view();
        assertThat(view.recipes()).singleElement().satisfies(r -> {
            assertThat(r.outcome()).isEqualTo("pkg:outcome/daily-sales-report@1.1");
            assertThat(r.runs()).isEqualTo(1);
            assertThat(r.catalogued()).isEqualTo(Map.of("passes", 8L, "copies", 3L));
            assertThat(r.measured()).isEqualTo(Map.of("passes", 8.0, "copies", 3.0));
            assertThat(r.disagreements()).isEmpty();
        });
        assertThat(view.planned().catalogued()).isEqualTo(Map.of("passes", 2L, "copies", 1L));
        assertThat(view.planned().runs()).isZero();
        assertThat(view.summary()).isEqualTo("1 run of pkg:outcome/daily-sales-report@1.1: 8 passes and 3 copies a"
                + " run, as the catalogue says. By the catalogue the planner's plan makes 2 passes and 1 copy;"
                + " it hasn't run yet.");
    }
}
