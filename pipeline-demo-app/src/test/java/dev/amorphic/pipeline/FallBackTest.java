package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.pipeline.steps.TeamSteps;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Slice 7: once published, falling back is the change in reverse, instant, and puts the bundle back on trial. A forced
 * fault in the pass makes its report wrong, and it is withdrawn with the evidence.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FallBackTest {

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

    @Autowired
    Deliveries deliveries;

    @Autowired
    Governance governance;

    @Autowired
    FileCatalogue workshop;

    @Autowired
    TeamSteps steps;

    @Test
    @Order(1)
    void publishedAfterTheWaitTheBundleServesAndTheTeamsAreTheFallback() throws IOException {
        Trials.onTrial(planning, records, workshop);
        DeliveriesTest.WEEK.forEach(runs::run);
        Trials.OWNERS.forEach(o -> governance.approve("publish-1.2", o));
        runs.run("2026-12-12");

        NightlyRuns.RunRecord run = runs.run("2026-12-13");

        assertThat(run.outcome()).isEqualTo("pkg:outcome/daily-sales-report@1.2");
        assertThat(run.environment()).isEqualTo("live");
        assertThat(run.shadow().outcome()).isEqualTo("pkg:outcome/daily-sales-report@1.1");
        assertThat(run.passes()).isEqualTo(2);
    }

    @Test
    @Order(2)
    void fallingBackBringsTheOldReportBackAtOnce() {
        Governance.Outcome o = governance.fallBack("you", "a board member questioned a figure");

        assertThat(o.refused()).isNull();
        Deliveries.Inventory inventory = deliveries.inventory();
        assertThat(inventory.names()).filteredOn(h -> h.environment().equals("live")).singleElement()
                .satisfies(h -> assertThat(h.recipe()).isEqualTo("pkg:outcome/daily-sales-report@1.1"));
        assertThat(inventory.recipes()).extracting(Deliveries.RecipeState::role)
                .contains("in use: makes the live report", "on trial: its report goes to shadow");
        assertThat(deliveries.view(null).trial().needed()).isEqualTo(7);
    }

    @Test
    @Order(3)
    void aWrongReportIsWithdrawnWithItsEvidence() {
        steps.faultInPass(true);
        try {
            runs.run("2026-12-14");
        } finally {
            steps.faultInPass(false);
        }

        assertThat(governance.proposals()).singleElement().satisfies(p -> {
            assertThat(p.id()).isEqualTo("withdraw-1.2");
            assertThat(p.owners()).isEmpty();
            assertThat(p.evidence()).anyMatch(e -> e.contains("complete failed"));
            assertThat(p.evidence()).anyMatch(e -> e.contains("rows differ"));
        });
        assertThat(governance.approve("withdraw-1.2", "you").refused()).isNull();

        assertThat(deliveries.inventory().recipes()).filteredOn(r -> r.recipe().endsWith("@1.2"))
                .singleElement().satisfies(r -> {
                    assertThat(r.role()).isEqualTo("withdrawn");
                    assertThat(r.withdrawn()).contains("2026-12-14");
                });
        assertThat(deliveries.view(null).shows()).extracting(Deliveries.Shows::environment).containsExactly("live");
        assertThat(runs.run("2026-12-15").shadow()).isNull();
    }
}
