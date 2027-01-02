package dev.amorphic.expectation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Cases that can be marked by comparing: a greeter, and what it should say. */
class EvalSetTest {

    static final Address REPLY = Address.parse("pkg:schema/greeting@1.0");
    static final Address GREETER = Address.parse("pkg:amorphic/greeter@1.0?lang=java");
    static final EvalSet SET = read("""
            { "address": "pkg:evals/greeter@1.0", "asks": "pkg:schema/greet@1.0", "replies": "pkg:schema/greeting@1.0",
              "cases": [
                { "id": "Ana", "slice": "a name", "ask": { "name": "Ana" }, "answer": { "text": "Hello, Ana" } },
                { "id": "nobody", "slice": "no name", "ask": { "name": "" }, "answer": { "text": "Hello" } } ] }
            """);

    static EvalSet read(String json) {
        try {
            return EvalSet.read(new ObjectMapper().readTree(json));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static EvalRun run(UnaryOperator<Envelope> greeter) {
        return SET.run("greeter-1", GREETER, greeter);
    }

    static Envelope say(Envelope request, Address schema, String text) {
        return Envelope.reply(request, new Aspect(schema, Envelope.body().put("text", text).put("mood", "cheerful")));
    }

    static List<EvalRun.Result> results(EvalRun run) {
        return run.cases().stream().map(EvalRun.Case::result).toList();
    }

    @Test
    void eachCaseIsSentOnceAndAnythingElseInTheAnswerIsAllowed() {
        List<String> asked = new ArrayList<>();
        EvalRun run = run(q -> {
            String name = q.primary().body().path("name").asText();
            asked.add(q.primary().schema() + " " + name);
            return say(q, REPLY, name.isEmpty() ? "Hello" : "Hello, " + name);
        });
        assertThat(asked).containsExactly("pkg:schema/greet@1.0 Ana", "pkg:schema/greet@1.0 ");
        assertThat(results(run)).containsExactly(EvalRun.Result.RIGHT, EvalRun.Result.RIGHT);
        assertThat(run.instance()).isEqualTo("pkg:instance/greeter-1");
        assertThat(run.realises()).isEqualTo(GREETER);
        assertThat(run.evalSet()).isEqualTo(SET.address());
    }

    @Test
    void anotherAnswerAnErrorAndAnswersOfAnotherKindAreWrong() {
        assertThat(results(run(q -> say(q, REPLY, "Hello, ")))).containsExactly(EvalRun.Result.WRONG, EvalRun.Result.WRONG);
        assertThat(results(run(q -> q.primary().body().path("name").asText().isEmpty() ? Envelope.error(q, "who?")
                : say(q, REPLY, "Hello, Ana")))).containsExactly(EvalRun.Result.RIGHT, EvalRun.Result.WRONG);
        assertThat(results(run(q -> say(q, Address.parse("pkg:schema/greeting@2.0"), "Hello"))))
                .containsExactly(EvalRun.Result.WRONG, EvalRun.Result.WRONG);
    }

    @Test
    void oneThatCantBeReachedHasShownNothing() {
        assertThatThrownBy(() -> run(q -> {
            throw new IllegalStateException("nobody is in");
        })).hasMessage("nobody is in");
    }

    @Test
    void aSetWithNothingInItCouldShowNothing() {
        assertThatThrownBy(() -> read("""
                { "address": "pkg:evals/greeter@1.0", "asks": "pkg:schema/greet@1.0", "replies": "pkg:schema/greeting@1.0" }
                """)).hasMessageContaining("has no cases");
    }

    @Test
    void theLatestRunOfEachInstanceOverEachSetIsKnown(@TempDir Path dir) {
        EvalRunLog log = new EvalRunLog(dir.resolve("runs.jsonl"));
        Instant at = Instant.parse("2027-01-02T10:00:00Z");
        EvalRun bad = run(q -> Envelope.error(q, "asleep"));
        EvalRun good = run(q -> say(q, REPLY, q.primary().body().path("name").asText().isEmpty() ? "Hello" : "Hello, Ana"));
        EvalRun other = SET.run("greeter-2", GREETER, q -> Envelope.error(q, "asleep"));
        log.append(at, bad);
        log.append(at.plusSeconds(1), other);
        log.append(at.plusSeconds(2), good);

        List<EvalRunLog.Entry> latest = List.of(new EvalRunLog.Entry(at.plusSeconds(1), other),
                new EvalRunLog.Entry(at.plusSeconds(2), good));
        assertThat(log.latest()).isEqualTo(latest);
        assertThat(new EvalRunLog(dir.resolve("runs.jsonl")).latest()).isEqualTo(latest);
    }
}
