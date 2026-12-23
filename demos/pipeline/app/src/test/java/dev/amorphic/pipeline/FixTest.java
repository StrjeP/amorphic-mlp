package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.expectation.Differs;
import java.nio.file.Files;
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
 * Slice 9: from January the tills send refunds, and the sum counts them as sales. Reporting's fix is meant to differ:
 * a row of the report that changes by what the refunds account for is expected; one the rule doesn't account for (an
 * old till writes "yes") is signed off by hand. Published, the fix corrects past nights by moving their names to
 * reports rebuilt once, in shadow.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FixTest {

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    NightlyRuns runs;

    @Autowired
    Fixes fixes;

    @Autowired
    Deliveries deliveries;

    @Autowired
    Governance governance;

    @Autowired
    DeliveryLog log;

    Deliveries.Night night(String night) {
        return deliveries.view(null).nights().stream().filter(n -> n.night().equals(night)).findFirst().orElseThrow();
    }

    @Test
    @Order(1)
    void theFixGoesOnTrialSayingWhereItDiffers() {
        Trials.nights("2027-01-04", "2027-01-10").forEach(runs::run);

        Fixes.Added added = fixes.refunds();

        assertThat(added.outcome()).isEqualTo("pkg:outcome/daily-sales-report@1.2");
        assertThat(added.step()).isEqualTo("pkg:pipeline/reporting-sum-by-region@1.1?lang=java");
        assertThat(deliveries.trialRecipe()).hasToString("pkg:outcome/daily-sales-report@1.2");
    }

    @Test
    @Order(2)
    void rowsTheRuleAccountsForAreExpectedTheOthersAreHeldForSignOff() {
        Trials.nights("2027-01-11", "2027-01-13").forEach(runs::run);

        Deliveries.Night plain = night("2027-01-11");
        assertThat(plain.shadow().state()).isEqualTo("met");
        assertThat(plain.match().asDeclared()).isTrue();
        assertThat(plain.match().rows()).isNotEmpty().allMatch(r -> r.kind() == Differs.Kind.EXPECTED);

        Deliveries.Night oldTill = night("2027-01-12");
        assertThat(oldTill.shadow().state()).isEqualTo("held");
        assertThat(oldTill.match().rows()).anyMatch(r -> r.kind() == Differs.Kind.TO_SIGN_OFF)
                .noneMatch(r -> r.kind() == Differs.Kind.UNEXPLAINED);
        assertThat(governance.proposals()).extracting(Governance.Proposal::id)
                .containsExactly("sign-off-1.2-2027-01-12");
    }

    @Test
    @Order(3)
    void signedOffTheFixIsValidatedByHandAndProposedToEveryOwner() {
        assertThat(governance.approve("sign-off-1.2-2027-01-12", "reporting").refused()).isNull();

        assertThat(night("2027-01-12").shadow().state()).isEqualTo("met");
        assertThat(deliveries.differs(deliveries.trialRecipe()).validatedByHand()).isTrue();
        assertThat(records.resolve("regressions.jsonl")).exists();
        Governance.Proposal publish = governance.proposals().stream().filter(p -> p.id().equals("publish-1.2"))
                .findFirst().orElseThrow();
        assertThat(publish.evidence()).anyMatch(e -> e.contains("only where it should") && e.contains("signed off by a person"));
        assertThat(publish.owners()).extracting(Governance.Owner::owner).containsExactlyElementsOf(Trials.OWNERS);
    }

    @Test
    @Order(4)
    void publishedPastNightsAreRebuiltOnceInShadowAndTheirNamesMoved() throws Exception {
        Trials.OWNERS.forEach(o -> governance.approve("publish-1.2", o));
        runs.run("2027-01-14");
        assertThat(deliveries.servingRecipe()).hasToString("pkg:outcome/daily-sales-report@1.2");

        Trials.nights("2027-01-04", "2027-01-10").forEach(runs::replay);

        Governance.Proposal correct = governance.proposals().stream().filter(p -> p.kind().equals("correct"))
                .findFirst().orElseThrow();
        assertThat(correct.id()).isEqualTo("correct-2027-01-04-to-2027-01-13");
        assertThat(correct.moves()).hasSize(10);
        int runsBefore = runs.runs().size();
        assertThat(governance.approve(correct.id(), "reporting").refused()).isNull();

        assertThat(runs.runs()).hasSize(runsBefore);
        Delivery first = log.of(deliveries.location(), Delivery.LIVE, "2027-01-04").orElseThrow();
        assertThat(first.recipe()).hasToString("pkg:outcome/daily-sales-report@1.2");
        assertThat(log.shows(deliveries.location(), Delivery.LIVE).orElseThrow().cycle()).isEqualTo("2027-01-14");
        assertThat(log.shows(deliveries.location(), Delivery.SHADOW).orElseThrow().cycle()).isEqualTo("2027-01-14");
        assertThat(governance.proposals()).noneMatch(p -> p.kind().equals("correct"));
        assertThat(Files.readAllLines(records.resolve("regressions.jsonl"))).isNotEmpty();
    }
}
