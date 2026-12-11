package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.pipeline.steps.TeamSteps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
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
 * Slice 7: after a week on trial the governor proposes publishing the bundle; approving moves the live name to the
 * report it already made, nothing rebuilt, and the teams' recipe swaps into shadow as the fallback. Falling back is the
 * change in reverse, instant. A forced fault in the pass makes the bundle's report wrong, and it is withdrawn.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class GovernanceTest {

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
    FileCatalogue published;

    @Autowired
    TeamSteps steps;

    @Test
    @Order(1)
    void aWeekOnTrialIsProposedForPublishing() throws IOException {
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
        assertThat(governance.proposals()).isEmpty();
        DeliveriesTest.WEEK.forEach(runs::run);

        assertThat(governance.proposals()).singleElement().satisfies(p -> {
            assertThat(p.id()).isEqualTo("publish-1.2");
            assertThat(p.evidence().get(0)).startsWith("met its expectation 7 nights in a row");
            assertThat(p.moves()).extracting(Governance.Move::environment).containsExactly("live", "shadow");
        });
    }

    @Test
    @Order(2)
    void publishingMovesTheLiveNameWithNoRebuild() {
        int runsBefore = runs.runs().size();
        Governance.Outcome o = governance.approve("publish-1.2", "you");

        assertThat(o.refused()).isNull();
        assertThat(o.decision().changes()).hasSize(2).allMatch(c -> c.startsWith("pkg:catalogue/pipeline change "));
        assertThat(runs.runs()).hasSize(runsBefore);
        Deliveries.Inventory inventory = deliveries.inventory();
        assertThat(inventory.names()).filteredOn(h -> h.environment().equals("live")).singleElement().satisfies(h -> {
            assertThat(h.dataset()).isEqualTo("pkg:dataset/daily-sales-report?id=2026-12-10.2");
            assertThat(h.recipe()).isEqualTo("pkg:outcome/daily-sales-report@1.2");
        });
        assertThat(inventory.names()).filteredOn(h -> h.environment().equals("shadow")).singleElement()
                .satisfies(h -> assertThat(h.dataset()).isEqualTo("pkg:dataset/daily-sales-report?id=2026-12-10.1"));
        assertThat(inventory.recipes()).extracting(Deliveries.RecipeState::role)
                .contains("serving, delivers to live", "the fallback, delivers to shadow");
        assertThat(governance.decisions()).singleElement().extracting(Governance.Decision::rebuilt).asString()
                .startsWith("nothing");
    }

    @Test
    @Order(3)
    void theNextNightTheBundleIsLiveAndTheTeamsAreTheFallback() {
        NightlyRuns.RunRecord run = runs.run("2026-12-12");

        assertThat(run.outcome()).isEqualTo("pkg:outcome/daily-sales-report@1.2");
        assertThat(run.environment()).isEqualTo("live");
        assertThat(run.shadow().outcome()).isEqualTo("pkg:outcome/daily-sales-report@1.1");
        assertThat(run.shadow().environment()).isEqualTo("shadow");
        assertThat(run.passes()).isEqualTo(2);
    }

    @Test
    @Order(4)
    void fallingBackBringsTheOldReportBackAtOnce() {
        Governance.Outcome o = governance.fallBack("you", "a board member questioned a figure");

        assertThat(o.refused()).isNull();
        Deliveries.Inventory inventory = deliveries.inventory();
        assertThat(inventory.names()).filteredOn(h -> h.environment().equals("live")).singleElement()
                .satisfies(h -> assertThat(h.recipe()).isEqualTo("pkg:outcome/daily-sales-report@1.1"));
        assertThat(inventory.recipes()).extracting(Deliveries.RecipeState::role)
                .contains("serving, delivers to live", "on trial, delivers to shadow");
        // Back on trial, it earns its way in again.
        assertThat(deliveries.view(null).trial().needed()).isEqualTo(7);
    }

    @Test
    @Order(5)
    void aWrongReportIsWithdrawnWithItsEvidence() {
        steps.faultInPass(true);
        try {
            runs.run("2026-12-13");
        } finally {
            steps.faultInPass(false);
        }

        List<Governance.Proposal> proposals = governance.proposals();
        assertThat(proposals).singleElement().satisfies(p -> {
            assertThat(p.id()).isEqualTo("withdraw-1.2");
            assertThat(p.evidence()).anyMatch(e -> e.contains("complete failed"));
            assertThat(p.evidence()).anyMatch(e -> e.contains("rows differing"));
        });
        Governance.Outcome o = governance.approve("withdraw-1.2", "you");
        assertThat(o.refused()).isNull();

        assertThat(deliveries.inventory().recipes()).filteredOn(r -> r.recipe().endsWith("@1.2"))
                .singleElement().satisfies(r -> {
                    assertThat(r.role()).isEqualTo("withdrawn");
                    assertThat(r.withdrawn()).contains("2026-12-13");
                });
        assertThat(deliveries.view(null).shows()).extracting(Deliveries.Shows::environment).containsExactly("live");
        NightlyRuns.RunRecord next = runs.run("2026-12-10");
        assertThat(next.shadow()).isNull();
        assertThat(governance.decisions()).extracting(Governance.Decision::kind)
                .containsExactly("publish", "fall-back", "withdraw");
    }
}
