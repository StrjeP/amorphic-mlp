package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.catalogue.FileCatalogue;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
 * Slice 8: after a week on trial, publishing the bundle is proposed to the four teams whose steps it replaces. Each
 * approves, citing the same evidence; then the name waits for one more night. A withdrawn approval stops the wait.
 * Once published, the teams' recipe is held as the fallback per cycle, running only on nights a cycle still needs it,
 * and once every cycle is proved, it and the staging nothing writes any more are retired, one proposal each.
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
    Governance governance;

    @Autowired
    FileCatalogue workshop;

    static final String PUBLISH = "publish-1.2";

    Governance.Proposal proposal(String id) {
        return governance.proposals().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    String live() {
        return governance.inventory().names().stream().filter(h -> h.environment().equals("live")).findFirst()
                .orElseThrow().recipe();
    }

    @Test
    @Order(1)
    void aWeekOnTrialIsProposedToEveryTeamWhoseStepsItReplaces() throws IOException {
        Trials.onTrial(planning, records, workshop);
        assertThat(governance.proposals()).isEmpty();
        DeliveriesTest.WEEK.forEach(runs::run);

        Governance.Proposal p = proposal(PUBLISH);
        assertThat(p.owners()).extracting(Governance.Owner::owner).containsExactlyElementsOf(Trials.OWNERS);
        assertThat(p.owners()).filteredOn(o -> o.owner().equals("cleaning")).singleElement()
                .satisfies(o -> assertThat(o.concerns()).containsExactly("cleaning-check", "cleaning-dedupe"));
        assertThat(p.state()).startsWith("Waiting for intake, cleaning, enrichment and reporting");
        assertThat(p.evidence()).anyMatch(e -> e.contains("complete (2 checks passed)") && e.contains("deduplicated (1 check passed)"));
    }

    @Test
    @Order(2)
    void eachOwnerApprovesCitingTheSameEvidenceThenTheNameWaits() {
        assertThat(governance.approve(PUBLISH, "you").refused()).contains("approve as one of them");
        Trials.OWNERS.forEach(o -> assertThat(governance.approve(PUBLISH, o).refused()).isNull());
        assertThat(governance.approve(PUBLISH, "cleaning").refused()).contains("already approved");

        List<Governance.Decision> approvals = governance.decisions();
        assertThat(approvals).extracting(Governance.Decision::kind).containsOnly("approval");
        assertThat(approvals).extracting(Governance.Decision::evidence).containsOnly(approvals.get(0).evidence());
        assertThat(approvals).allMatch(d -> d.changes().isEmpty());
        assertThat(proposal(PUBLISH).state()).startsWith("Approved by all four owners")
                .contains("the first after 2026-12-10");
        assertThat(live()).endsWith("@1.1");
    }

    @Test
    @Order(3)
    void aWithdrawnApprovalStopsTheWait() {
        assertThat(governance.withdrawApproval(PUBLISH, "cleaning", "we want to see the 12th's input first")
                .refused()).isNull();

        runs.run("2026-12-12");

        assertThat(live()).endsWith("@1.1");
        assertThat(proposal(PUBLISH).state()).isEqualTo("Waiting for cleaning to approve.");
    }

    @Test
    @Order(4)
    void approvedAgainItPublishesAfterTheNextNightNothingRebuilt() {
        assertThat(governance.approve(PUBLISH, "cleaning").refused()).isNull();
        int runsBefore = runs.runs().size();

        NightlyRuns.RunRecord night = runs.run("2026-12-13");

        Governance.Decision published = governance.decisions().get(governance.decisions().size() - 1);
        assertThat(published.kind()).isEqualTo("publish");
        assertThat(published.by()).isEqualTo("governor");
        assertThat(published.night()).isEqualTo("2026-12-13");
        assertThat(published.changes()).hasSize(2);
        assertThat(published.moves()).extracting(Governance.Move::dataset)
                .containsExactly(night.shadow().dataset(), night.dataset());
        assertThat(runs.runs()).hasSize(runsBefore + 2); // that night's two runs, nothing more
        assertThat(live()).endsWith("@1.2");
        assertThat(governance.inventory().fallback().cycles()).extracting(c -> c.cycle())
                .containsExactly("daily", "weekly", "month-end", "quarter-end");
    }

    @Test
    @Order(5)
    void theFallbackRunsOnlyOnTheNightsACycleStillNeedsIt() {
        Map<String, Boolean> fallbackRan = Trials.nights("2026-12-14", "2026-12-31").stream()
                .collect(Collectors.toMap(n -> n, n -> runs.run(n).shadow() != null, (a, b) -> a,
                        java.util.TreeMap::new));

        // Seven clean nights let the ordinary nights go (the 20th); two clean Sundays the week ends (the 27th);
        // the year end is the month end and quarter end.
        assertThat(fallbackRan.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey))
                .containsExactly("2026-12-14", "2026-12-15", "2026-12-16", "2026-12-17", "2026-12-18", "2026-12-19",
                        "2026-12-20", "2026-12-27", "2026-12-31");
        assertThat(governance.inventory().fallback().released()).isTrue();
    }

    @Test
    @Order(6)
    void theFallbackAndTheStagingNothingWritesAreRetiredOneProposalEach() {
        assertThat(governance.proposals()).extracting(Governance.Proposal::id).containsExactly("retire-1.1");
        assertThat(governance.proposals().get(0).evidence()).contains("month end: not needed since 2026-12-31, after a good"
                + " month end");
        Trials.OWNERS.forEach(o -> assertThat(governance.approve("retire-1.1", o).refused()).isNull());

        assertThat(governance.proposals()).extracting(Governance.Proposal::id)
                .containsExactly("retire-staging-cleaning", "retire-staging-enrichment");
        assertThat(governance.approve("retire-staging-cleaning", "enrichment").refused()).isNotNull();
        assertThat(governance.approve("retire-staging-cleaning", "cleaning").refused()).isNull();
        assertThat(governance.approve("retire-staging-enrichment", "enrichment").refused()).isNull();

        assertThat(governance.proposals()).isEmpty();
        Deliveries.Inventory inventory = governance.inventory();
        assertThat(inventory.recipes()).filteredOn(r -> r.recipe().endsWith("@1.1")).singleElement()
                .satisfies(r -> assertThat(r.role()).isEqualTo("retired"));
        assertThat(inventory.staging()).extracting(Deliveries.Staging::location, s -> s.retired() != null)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("pkg:location/staging-intake", false),
                        org.assertj.core.groups.Tuple.tuple("pkg:location/staging-cleaning", true),
                        org.assertj.core.groups.Tuple.tuple("pkg:location/staging-enrichment", true));
        assertThat(inventory.names()).extracting(Deliveries.Holding::environment).containsExactly("live");
        assertThat(governance.decisions()).extracting(Governance.Decision::kind).filteredOn(k -> !k.equals("approval"))
                .containsExactly("approval-withdrawn", "publish", "retire", "retire", "retire");
    }
}
