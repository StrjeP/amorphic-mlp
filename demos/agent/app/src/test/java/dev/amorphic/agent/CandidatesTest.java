package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.agent.Candidates.Judged;
import dev.amorphic.agent.Candidates.State;
import dev.amorphic.expectation.EvalGate;
import dev.amorphic.expectation.EvalRun;
import dev.amorphic.expectation.EvalRun.Case;
import dev.amorphic.expectation.EvalRun.Result;
import dev.amorphic.expectation.EvalRunLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Judging a new version of one step. The candidate here answers as the published policy step did, except on one ticket. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class CandidatesTest {

    static final String OUTSIDE = "refund outside window";
    static final String RIGHT_TODAY = "T-0205";

    @TempDir
    static Path dir;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("agent.env", () -> dir.resolve("env").toString());
        r.add("agent.records", () -> dir.resolve("records").toString());
    }

    /** A copy of the demo's environment, its candidate's recordings replaced by made-up ones. */
    @BeforeAll
    static void environment() throws IOException {
        Path from = Path.of(System.getProperty("agent.env"));
        Path env = dir.resolve("env");
        try (Stream<Path> files = Files.walk(from)) {
            for (Path p : files.filter(f -> !from.relativize(f).startsWith(".run")).toList()) {
                Files.copy(p, env.resolve(from.relativize(p).toString()), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        String instances = Files.readString(env.resolve("instances.yaml"));
        String published = identity(instances, "policy-1.0-");
        Path recordings = env.resolve("recordings");
        Files.write(recordings.resolve(identity(instances, "policy-1.1-") + ".jsonl"),
                Files.readAllLines(recordings.resolve(published + ".jsonl")).stream()
                        .filter(l -> !l.contains("\"" + RIGHT_TODAY + "\"")).toList());
    }

    private static String identity(String instances, String start) {
        return instances.lines().filter(l -> l.contains("address: pkg:instance/" + start)).findFirst().orElseThrow()
                .replaceAll(".*address: pkg:instance/", "").strip();
    }

    @Autowired
    Governor governor;
    @Autowired
    EvalRunLog log;
    @Autowired
    Evals evals;

    @Test
    void aCandidateRunsInThePublishedPipelineAndIsComparedWhereBothHaveAnswered() {
        int recorded = evals.run().slices().stream().mapToInt(Evals.Slice::recorded).sum();

        Governor.Finding f = governor.look().get(0);

        assertThat(f.judged().candidate()).hasToString("pkg:support/policy@1.1?model=gpt-oss-120b");
        assertThat(f.judged().published()).hasToString("pkg:support/policy@1.0");
        assertThat(f.judged().compared()).isEqualTo(recorded - 1);
        assertThat(f.judged().cases()).isEqualTo(281);
        assertThat(f.judged().slices()).allSatisfy(s -> {
            assertThat(s.lost()).isEmpty();
            assertThat(s.gained()).isEmpty();
        });
        assertThat(f.judged().state()).isEqualTo(State.WAITING);
        assertThat(f.judged().gate()).isEqualTo(new EvalGate(0.05, Set.of(OUTSIDE, "hand to a person")));
    }

    @Test
    void eachRunIsKeptOnceAsEvidenceAboutTheInstanceThatAnswered() {
        governor.look();
        governor.look();

        List<EvalRun> kept = log.entries().stream().map(EvalRunLog.Entry::run).filter(r -> r.instance().startsWith("pkg:instance/policy")).toList();
        assertThat(kept).extracting(EvalRun::instance).doesNotHaveDuplicates().hasSizeGreaterThanOrEqualTo(2);
        EvalRun published = kept.get(0);
        assertThat(published.instance()).startsWith("pkg:instance/policy-1.0-");
        assertThat(published.evalSet().toString()).matches("pkg:evals/support-tickets@1\\.0\\?hash=[0-9a-f]{12}");
        assertThat(published.beside()).hasSize(3).noneMatch(b -> b.startsWith("policy"));
        assertThat(kept).allSatisfy(r -> assertThat(r.beside()).isEqualTo(published.beside()));
    }

    static final EvalGate GATE = new EvalGate(0.05, Set.of(OUTSIDE));

    static final Address SET = Address.parse("pkg:evals/support-tickets@1.0");

    static final Map<String, Integer> SIZES = Map.of("partial refund", 30, OUTSIDE, 1);
    static final Map<String, Integer> MORE = Map.of("partial refund", 31, OUTSIDE, 1);

    static EvalRun run(String version, int partialRight) {
        List<Case> cases = new java.util.ArrayList<>(IntStream.range(0, 30).mapToObj(i -> new Case("T-" + (300 + i),
                "partial refund", i < partialRight ? Result.RIGHT : Result.WRONG)).toList());
        cases.add(new Case("T-200", OUTSIDE, Result.RIGHT));
        return new EvalRun("policy-" + version, Address.parse("pkg:support/policy@" + version), Set.of("draft-1.0"), SET, cases);
    }

    @Test
    void aFixThatGoesTooFarIsHeldNamingTheCustomers() {
        Judged j = Candidates.judge(GATE, run("1.0", 30), run("1.1", 22), SIZES, null);

        assertThat(j.state()).isEqualTo(State.HELD);
        assertThat(Governor.reasons(j)).singleElement().asString()
                .startsWith("8 customers answered right today would be answered wrong, in \"partial refund\" (T-322, T-323,")
                .endsWith("chance would do this about 1 time in 256");
    }

    @Test
    void untilItsSliceIsCompleteItOnlyWarns() {
        Judged j = Candidates.judge(GATE, run("1.0", 30), run("1.1", 22), MORE, null);

        assertThat(j.state()).isEqualTo(State.WAITING);
        assertThat(Governor.reasons(j)).containsExactly("losing more than it gains so far in \"partial refund\" (8 lost,"
                + " 0 gained, 30 of 31 compared), which is judged once all 31 are",
                "31 of 32 tickets compared so far, and nothing holds it yet");
    }

    @Test
    void oneCustomerIsEnoughWhereNoneMayBeWorseOff() {
        EvalRun before = run("1.0", 30);
        EvalRun now = new EvalRun("policy-1.1", Address.parse("pkg:support/policy@1.1"), before.beside(), SET,
                before.cases().stream().map(c -> c.slice().equals(OUTSIDE) ? new Case(c.id(), c.slice(), Result.WRONG) : c).toList());

        assertThat(Governor.reasons(Candidates.judge(GATE, before, now, SIZES, null))).containsExactly("1 customer answered right"
                + " today would be answered wrong, in \"" + OUTSIDE + "\" (T-200): no customer there may be worse off");
    }

    @Test
    void nothingHeldIsReadyOnlyOnceEveryTicketIsCompared() {
        assertThat(Candidates.judge(GATE, run("1.0", 20), run("1.1", 30), SIZES, null).state()).isEqualTo(State.READY);
        assertThat(Candidates.judge(GATE, run("1.0", 20), run("1.1", 30), MORE, null).state()).isEqualTo(State.WAITING);
        assertThat(Candidates.judge(GATE, run("1.0", 20), run("1.1", 30).only(Set.of()), SIZES, null).state()).isEqualTo(State.WAITING);
    }
}
