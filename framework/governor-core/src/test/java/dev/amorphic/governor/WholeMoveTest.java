package dev.amorphic.governor;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.inventory.HealthCheck;
import dev.amorphic.inventory.Instances;
import dev.amorphic.inventory.MetaCheck;
import dev.amorphic.inventory.ObservedInventory;
import dev.amorphic.inventory.RoutingView;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * One approval for a whole move: the module inside the app takes over from the service, 10%, then 50%, then everyone,
 * with the pricing demo's own rules, catalogue and tables. Here an applied table goes live, as it does in the app.
 */
class WholeMoveTest {

    static final Path ENV = RuleGovernorTest.ENV;
    static final String J11 = RuleGovernorTest.J11;
    static final Duration T = Duration.ofSeconds(2);

    @TempDir
    Path dir;

    RoutingView table;
    EvidenceView evidence;
    Catalogue catalogue = Catalogue.load(ENV.resolve("catalogue.yaml"));
    Path rules;
    DecisionLog log;
    RuleGovernor governor;

    @BeforeEach
    void theModuleIsComparedAndMatches() throws Exception {
        rules = Files.copy(ENV.resolve("governor-rules.yaml"), dir.resolve("rules.yaml"));
        log = new DecisionLog(dir.resolve("decisions.jsonl"));
        governor = governor();
        live(RuleGovernorTest.stageFile("4a"), 8);
        matched(1200);
    }

    RuleGovernor governor() {
        var inventory = new ObservedInventory(() -> table, () -> evidence,
                (url, timeout) -> new HealthCheck(HealthCheck.Status.UP, url + "/health", 1L, "200"),
                (url, timeout) -> MetaCheck.answered("java-1", table.roles().getFirst().address()), () -> CatalogueView.unknown(catalogue),
                () -> Instances.NONE, 100, Clock.systemUTC(), Map.of(),
                dir.resolve(java.util.UUID.randomUUID() + ".jsonl"));
        return new RuleGovernor(inventory, () -> catalogue, () -> RuleTable.load(rules), (yaml, source) -> {
            live(yaml, table.generation() + 1);
            return new TableSink.Accepted(table.generation());
        }, Clock.systemUTC()).recording(log);
    }

    void live(String yaml, long generation) {
        try {
            table = RuleGovernorTest.stage(yaml, generation);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        evidence = new EvidenceView(generation, List.of(), List.of()); // evidence starts again with each table
    }

    void matched(long answers) {
        evidence = RuleGovernorTest.compared(table.generation(), J11, J11, answers, 0);
    }

    String routing() {
        return Tables.render(table.roles());
    }

    Proposal proposed() {
        return ((Governor.Proposed) governor.propose(T)).proposal();
    }

    void approveTheWholeMove() {
        assertThat(governor.approveWholeMove(proposed().id(), "sam", T)).isInstanceOf(Governor.Applied.class);
    }

    Decision lastDecision() {
        return log.read().getLast();
    }

    static String stage4b(int weight) throws Exception {
        return RuleGovernorTest.stageFile("4b").replace("weight: 10", "weight: " + weight);
    }

    @Test
    void theProposalSaysWhatApprovingTheWholeMoveWouldLetItDo() {
        assertThat(proposed().wholeMove()).isEqualTo("Let " + J11 + " inside the app answer 10% of calls, then 50%,"
                + " then every call. Each step needs its own evidence first, and one answer that differs ends the"
                + " approval.");
    }

    @Test
    void oneApprovalTakesItAllTheWayAStepAtATimeAsEachEarnsItsEvidence() throws Exception {
        approveTheWholeMove();
        assertThat(routing()).isEqualTo(stage4b(10));

        matched(99); // 100 are needed
        assertThat(governor.carryOn(T)).isInstanceOf(Governor.StillWaiting.class);
        assertThat(routing()).isEqualTo(stage4b(10));

        matched(150);
        assertThat(governor.carryOn(T)).isInstanceOfSatisfying(Governor.Moved.class, m -> assertThat(m.finished()).isFalse());
        assertThat(routing()).isEqualTo(stage4b(50));
        assertThat(governor.carryOn(T)).as("nothing is compared yet").isInstanceOf(Governor.StillWaiting.class);

        matched(1238);
        assertThat(governor.carryOn(T)).isInstanceOfSatisfying(Governor.Moved.class, m -> assertThat(m.finished()).isTrue());
        assertThat(routing()).isEqualTo(RuleGovernorTest.stageFile("4c"));

        // It ends there. Switching the service off is another move, and somebody has to be asked.
        matched(1200);
        assertThat(governor.carryOn(T)).isEqualTo(new Governor.NothingApproved());
        assertThat(routing()).isEqualTo(RuleGovernorTest.stageFile("4c"));
        assertThat(proposed().rule()).isEqualTo("retire-service");
    }

    @Test
    void theRecordSaysWhatWasApprovedAndWhatTheGovernorThenDid() {
        approveTheWholeMove();
        matched(150);
        governor.carryOn(T);
        matched(1238);
        governor.carryOn(T);

        assertThat(new DecisionLog(dir.resolve("decisions.jsonl")).read())
                .extracting(Decision::by, Decision::how, Decision::change, Decision::rule, Decision::generation)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("sam", "approved in advance", "move", null, null),
                        org.assertj.core.groups.Tuple.tuple("sam", "as approved in advance", "table", "in-process-to-canary", 9L),
                        org.assertj.core.groups.Tuple.tuple("sam", "as approved in advance", "table", "raise-canary", 10L),
                        org.assertj.core.groups.Tuple.tuple("sam", "as approved in advance", "table", "promote", 11L),
                        org.assertj.core.groups.Tuple.tuple("governor", "ended", "move", null, null));
        assertThat(lastDecision().why()).isEqualTo(J11 + " answers everyone, so the move is finished.");
    }

    @Test
    void oneAnswerThatDiffersEndsIt() throws Exception {
        approveTheWholeMove();
        evidence = RuleGovernorTest.compared(table.generation(), J11, J11, 5000, 1);

        assertThat(governor.carryOn(T)).isInstanceOfSatisfying(Governor.Ended.class,
                e -> assertThat(e.why()).contains("1 of 5001 answers differed"));
        assertThat(routing()).isEqualTo(stage4b(10));
        assertThat(lastDecision().by()).isEqualTo("governor");

        // However well it does from here, somebody is asked.
        matched(1200);
        assertThat(governor.carryOn(T)).isEqualTo(new Governor.NothingApproved());
        assertThat(routing()).isEqualTo(stage4b(10));
    }

    @Test
    void oneAnswerThatDiffersEndsItEvenIfNoRuleHoldsOnIt() throws Exception {
        String text = Files.readString(rules);
        String without = text.replace("when: mismatch", "when: shadow-withdrawn");
        assertThat(without).isNotEqualTo(text);
        Files.writeString(rules, without);
        approveTheWholeMove();
        evidence = RuleGovernorTest.compared(table.generation(), J11, J11, 5000, 1);

        assertThat(governor.carryOn(T)).isInstanceOf(Governor.Ended.class);
        assertThat(routing()).isEqualTo(stage4b(10));
    }

    @Test
    void aPersonCanTakeItBack() throws Exception {
        approveTheWholeMove();
        assertThat(governor.takeBack("alex", T)).isInstanceOf(Governor.Ended.class);
        matched(5000);

        assertThat(governor.carryOn(T)).isEqualTo(new Governor.NothingApproved());
        assertThat(routing()).isEqualTo(stage4b(10));
        assertThat(lastDecision().by()).isEqualTo("alex");
        assertThat(governor.takeBack("alex", T)).isEqualTo(new Governor.NothingApproved());
    }

    @Test
    void changingWhereCallsGoEndsIt() throws Exception {
        approveTheWholeMove();
        live(stage4b(20), table.generation() + 1); // somebody applied a table by hand
        matched(5000);

        assertThat(governor.carryOn(T)).isInstanceOfSatisfying(Governor.Ended.class,
                e -> assertThat(e.why()).contains("changed in some other way"));
        assertThat(routing()).isEqualTo(stage4b(20));
    }

    @Test
    void aTableThatOnlyHasTheSameNumberEndsIt() throws Exception {
        approveTheWholeMove();
        live(stage4b(20), table.generation()); // the numbers start again when the app does
        matched(5000);
        assertThat(governor.carryOn(T)).isInstanceOf(Governor.Ended.class);
    }

    @Test
    void approvingAStepOnItsOwnEndsIt() {
        approveTheWholeMove();
        matched(150);
        governor.approve(proposed().id(), "alex", T);
        matched(1238);
        assertThat(governor.carryOn(T)).isInstanceOf(Governor.Ended.class);
    }

    @Test
    void easierRulesEndIt() throws Exception {
        approveTheWholeMove();
        Files.writeString(rules, Files.readString(rules).replace("gate: 100\n", "gate: 1\n"));
        matched(5);
        assertThat(governor.carryOn(T)).isInstanceOfSatisfying(Governor.Ended.class,
                e -> assertThat(e.why()).contains("rules"));
        assertThat(routing()).isEqualTo(stage4b(10));
    }

    @Test
    void itRestsOnTheRulesAsTheyWereWhenItWasProposed() throws Exception {
        Proposal p = proposed();
        Files.writeString(rules, Files.readString(rules).replace("gate: 100\n", "gate: 1\n"));
        governor.approveWholeMove(p.id(), "sam", T);
        matched(5);
        assertThat(governor.carryOn(T)).isInstanceOf(Governor.Ended.class);
        assertThat(routing()).isEqualTo(stage4b(10));
    }

    @Test
    void withdrawingTheVersionEndsIt() throws Exception {
        approveTheWholeMove();
        catalogue = new Catalogue(Map.of());
        matched(150);
        assertThat(governor.carryOn(T)).isInstanceOfSatisfying(Governor.Ended.class,
                e -> assertThat(e.why()).contains("withdrawn"));
    }

    @Test
    void aGovernorThatRestartsCarriesOnFromTheRecord() throws Exception {
        approveTheWholeMove();
        governor = governor();
        matched(150);
        assertThat(governor.carryOn(T)).isInstanceOf(Governor.Moved.class);
        assertThat(routing()).isEqualTo(stage4b(50));
    }

    @Test
    void anOlderApprovalIsNotUsedForALaterMove() throws Exception {
        approveTheWholeMove();
        matched(150);
        governor.carryOn(T);
        matched(1238);
        governor.carryOn(T);

        live(stage4b(10), 20); // later somebody goes back, by hand
        matched(5000);
        assertThat(governor.carryOn(T)).isEqualTo(new Governor.NothingApproved());
        assertThat(routing()).isEqualTo(stage4b(10));
    }

    @Test
    void onlyOneWholeMoveAtATime() {
        approveTheWholeMove();
        matched(150);
        assertThat(governor.approveWholeMove(proposed().id(), "sam", T)).isInstanceOfSatisfying(Governor.Rejected.class,
                r -> assertThat(r.reason()).contains("approved already"));
    }

    @Test
    void aProposalThatIsNotTheStartOfAMoveIsApprovedOnItsOwn() throws Exception {
        live(RuleGovernorTest.stageFile("4c"), 11);
        matched(1200);
        Proposal p = proposed();
        assertThat(p.wholeMove()).isNull();
        assertThat(governor.approveWholeMove(p.id(), "sam", T)).isInstanceOf(Governor.Rejected.class);
        assertThat(log.read()).isEmpty();
        assertThat(routing()).isEqualTo(RuleGovernorTest.stageFile("4c"));
    }

    @Test
    void aWithdrawnVersionCannotBeGivenAWholeMove() throws Exception {
        catalogue = CatalogueLog.parse(Files.readString(ENV.resolve("catalogue.yaml")) + "\n  - entry: " + J11
                + "\n    lifecycle: { withdrawn: It rounds down. }\n", ENV, "the demo's, later")
                .fold(Address.parse("pkg:catalogue/demo")).catalogue();
        live(stage4b(10), 9);
        matched(150);
        assertThat(proposed().wholeMove()).isNull();
    }

    @Test
    void theLastStepIsNotAWholeMove() throws Exception {
        live(stage4b(50), 10);
        matched(1238);
        assertThat(proposed().rule()).isEqualTo("promote");
        assertThat(proposed().wholeMove()).isNull();
    }

    @Test
    void withNothingApprovedItDoesNothing() throws Exception {
        assertThat(governor.carryOn(T)).isEqualTo(new Governor.NothingApproved());
        assertThat(routing()).isEqualTo(RuleGovernorTest.stageFile("4a"));
    }
}
