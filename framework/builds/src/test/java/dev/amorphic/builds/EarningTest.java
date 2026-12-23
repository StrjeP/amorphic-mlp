package dev.amorphic.builds;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A new greeter earning its place beside the old one. */
class EarningTest {

    private final Gate gate = new Gate(3);
    private final List<List<String>> names = List.of(List.of("Ann"), List.of("Bo"), List.of("Cy"));
    private final LocalDate monday = LocalDate.of(2027, 3, 1);

    private Run run(Run.Kind kind, LocalDate day, String greeting) {
        return Run.of("abc", kind, day, names, name -> "Hello " + name.get(0), name -> greeting + " " + name.get(0));
    }

    @Test
    void casesAreNotEnoughAndNeitherAreComparisonsAlone() {
        assertThat(gate.judge(List.of()).state()).isEqualTo(Gate.State.UNTRIED);
        assertThat(gate.judge(List.of(run(Run.Kind.LIVE, monday, "Hello"))).state()).isEqualTo(Gate.State.UNTRIED);
        Run cases = run(Run.Kind.CASES, null, "Hello");
        assertThat(gate.judge(List.of(cases)).state()).isEqualTo(Gate.State.COMPARING);
        assertThat(gate.judge(List.of(cases, run(Run.Kind.LIVE, monday, "Hello"))).state()).isEqualTo(Gate.State.EARNED);
    }

    @Test
    void aWrongCaseFailsItAndOneDifferenceHoldsIt() {
        assertThat(gate.judge(List.of(run(Run.Kind.CASES, null, "Hi"))).state()).isEqualTo(Gate.State.FAILED_CASES);
        var held = gate.judge(List.of(run(Run.Kind.CASES, null, "Hello"), run(Run.Kind.LIVE, monday, "Hello"),
                run(Run.Kind.REPLAY, monday, "Hi")));
        assertThat(held.state()).isEqualTo(Gate.State.HELD);
        assertThat(held.differs()).first().isEqualTo(new Run.Difference(List.of("Ann"), "Hello Ann", "Hi Ann"));
    }

    @Test
    void aCaseAddedLaterIsTriedAndTheLastRunOfTheCasesCounts() {
        var log = new EvidenceLog(null);
        Run before = run(Run.Kind.CASES, null, "Hello");
        assertThat(log.record(before)).isTrue();
        assertThat(log.record(before)).isFalse();

        // A fourth case joins them, and this greeter gets it wrong.
        var more = new java.util.ArrayList<>(names);
        more.add(List.of("Dee"));
        Run after = Run.of("abc", Run.Kind.CASES, null, more, name -> "Hello " + name.get(0),
                name -> name.get(0).equals("Dee") ? "Hi Dee" : "Hello " + name.get(0));
        assertThat(log.record(after)).isTrue();

        var standing = gate.judge(log.of("abc"));
        assertThat(standing.state()).isEqualTo(Gate.State.FAILED_CASES);
        assertThat(standing.cases()).isEqualTo(4);
        assertThat(standing.differs()).hasSize(1);
    }

    @Test
    void aDaysRequestsCountOnceAndAreReadBack(@TempDir Path folder) {
        var log = new EvidenceLog(folder.resolve("evidence.jsonl"));
        Run live = run(Run.Kind.LIVE, monday, "Hi");

        assertThat(log.record(live)).isTrue();
        assertThat(log.record(run(Run.Kind.LIVE, monday, "Hello"))).isFalse();
        assertThat(log.record(run(Run.Kind.LIVE, monday.plusDays(1), "Hello"))).isTrue();

        assertThat(new EvidenceLog(folder.resolve("evidence.jsonl")).of("abc")).hasSize(2).first().isEqualTo(live);
    }
}
