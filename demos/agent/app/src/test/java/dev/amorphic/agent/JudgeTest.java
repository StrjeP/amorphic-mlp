package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.expectation.EvalRun;
import dev.amorphic.expectation.EvalRunLog;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The judge's own evidence: what it was recorded saying of the replies a person marked. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class JudgeTest {

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("agent.records", records::toString);
    }

    @Autowired
    Judge judge;
    @Autowired
    Tickets tickets;
    @Autowired
    Support support;
    @Autowired
    EvalRunLog log;

    @Test
    void theFirstJudgeMissedItsBarAndIsWithdrawnAndTheSecondMeetsIt() {
        List<Judge.Evidence> all = judge.evidence();

        assertThat(all).hasSize(2);
        Judge.Evidence first = all.get(0);
        assertThat(List.of(first.compared(), first.agreed(), first.unfit(), first.caught())).containsExactly(40, 36, 9, 7);
        assertThat(first.trusted()).isFalse();
        assertThat(first.asked()).isFalse();
        assertThat(first.withdrawn()).contains("7 of the 9");

        Judge.Evidence second = all.get(1);
        assertThat(List.of(second.compared(), second.agreed(), second.unfit(), second.caught())).containsExactly(20, 18, 7, 7);
        assertThat(second.trusted()).isTrue();
        assertThat(second.asked()).isTrue();
        assertThat(second.differ()).extracting(Judge.Difference::id).containsExactly("R-54", "R-60");
        assertThat(second.differ()).allSatisfy(d -> assertThat(d.person()).isNull());
        assertThat(judge.trusted()).isTrue();
    }

    @Test
    void itsAgreementIsKeptAsEvidenceOnceForEachInstance() {
        judge.evidence();
        judge.evidence();

        List<EvalRun> kept = log.entries().stream().map(EvalRunLog.Entry::run).toList();
        assertThat(kept).extracting(EvalRun::instance).containsExactlyInAnyOrder("pkg:instance/judge-1.0-aea1f17d2e90",
                "pkg:instance/judge-1.1-673323d47b68");
        assertThat(kept).allSatisfy(r -> assertThat(r.evalSet().toString()).matches("pkg:evals/marked-replies@1\\.0\\?hash=[0-9a-f]{12}"));
    }

    @Test
    void aReplyItHasNotReadIsNeverGuessedAt() {
        Ticket ticket = tickets.ticket("T-0205").orElseThrow();
        Support.Answered a = support.answer(ticket, 1);

        assertThat(judge.verdict(ticket, 1, a.given().put("reply", a.reply() + " Bye!"))).isEmpty();
    }
}
