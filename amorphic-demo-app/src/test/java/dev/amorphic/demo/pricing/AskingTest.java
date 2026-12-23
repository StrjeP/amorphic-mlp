package dev.amorphic.demo.pricing;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.access.AccessException;
import dev.amorphic.access.Invoker;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.concierge.Answer;
import dev.amorphic.concierge.Request;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.governor.Decision;
import dev.amorphic.governor.DecisionLog;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The caller that follows the Concierge's directions, and what the app knows of who has served. */
class AskingTest {

    static final Address PYTHON = Address.parse("pkg:amorphic/pricing-calc@1.0?lang=python");
    static final Address JAVA = Address.parse("pkg:amorphic/pricing-calc@1.1?lang=java");
    static final String AT = "http://py-pricing:8000";
    static final Request ANY = new Request(Address.parse("pkg:amorphic/pricing-calc"), "me");

    static final Invoker ANSWERS = new LocalBinding(r -> PricingEnvelopes.reply(r, new BigDecimal("125.00"), "USD"));

    final ArrayDeque<Answer> answers = new ArrayDeque<>();

    static Answer to(Address version) {
        return new Answer.Directions(ANY, version, null, AT, null, "x", List.of(), Instant.EPOCH, List.of());
    }

    static Answer no() {
        return new Answer.NoMatch(ANY, "none", List.of(), Instant.EPOCH, List.of());
    }

    static InstanceRef who(Address realises) {
        return new InstanceRef("pkg:instance/someone", realises, null);
    }

    Asking.Outcome ask(Function<Answer.Directions, Bound> connect, Answer... said) {
        answers.addAll(List.of(said));
        return new Asking(r -> answers.removeFirst(), connect).price(ANY, "r1", new BigDecimal("100"), "GBP", "USD");
    }

    @Test
    void itGoesWhereItIsSent() {
        Asking.Outcome o = ask(d -> new Bound(ANSWERS, d.where(), who(d.version()), false), to(PYTHON));
        assertThat(o.amount()).isEqualTo("125.00");
        assertThat(o.answeredBy().realises()).isEqualTo(PYTHON);
        assertThat(o.gone()).isEmpty();
    }

    @Test
    void ifTheVersionHasGoneItAsksOnceMore() {
        Asking.Outcome o = ask(d -> {
            if (d.version().equals(PYTHON)) {
                throw new AddressTableException("nobody there");
            }
            return new Bound(ANSWERS, d.where(), who(d.version()), false);
        }, to(PYTHON), to(JAVA));
        assertThat(o.answeredBy().realises()).isEqualTo(JAVA);
        assertThat(o.gone()).containsExactly("nobody there");
    }

    @Test
    void itAsksTwiceAtMostAndThenSaysSo() {
        Asking.Outcome o = ask(d -> {
            throw new AccessException("nobody there");
        }, to(PYTHON), to(PYTHON), to(JAVA));
        assertThat(o.failed()).isTrue();
        assertThat(o.gone()).hasSize(2);
        assertThat(answers).hasSize(1);
    }

    @Test
    void somebodyElseAnsweringIsTheSameAsNobodyThere() {
        Asking.Outcome o = ask(d -> new Bound(ANSWERS, d.where(), who(JAVA), false), to(PYTHON), no());
        assertThat(o.amount()).isNull();
        assertThat(o.answer()).isInstanceOf(Answer.NoMatch.class);
        assertThat(o.failed()).isFalse();
        assertThat(o.gone()).containsExactly("sent to " + PYTHON + ", but " + JAVA + " answered");
    }

    @Test
    void aVersionThatSaysNoIsntAskedAgain() {
        Invoker refuses = new LocalBinding(r -> dev.amorphic.envelope.Envelope.error(r, "unknown currency"));
        Asking.Outcome o = ask(d -> new Bound(refuses, d.where(), who(d.version()), false), to(PYTHON), to(PYTHON));
        assertThat(o.refused()).isEqualTo("unknown currency");
        assertThat(answers).hasSize(1);
    }

    @Test
    void whatHasServedComesFromTheTablesThatWerePutIntoUse(@TempDir Path dir) throws Exception {
        DecisionLog log = new DecisionLog(dir.resolve("decisions.jsonl"));
        Served served = new Served(() -> table("3"), log);
        assertThat(served.served(JAVA, "http://java-pricing:8080/")).isTrue();
        assertThat(served.served(JAVA, null)).as("the same version, inside the app").isFalse();
        assertThat(served.served(PYTHON, AT)).as("only the shadow, and no record of more").isFalse();

        log.record(Decision.byHand(Instant.EPOCH, "me", "stage-0.yaml", 1, text("0")));
        assertThat(served.served(PYTHON, AT)).isTrue();
        assertThat(served.served(PYTHON, "http://elsewhere:8000")).isFalse();
    }

    static String text(String step) {
        try {
            return Files.readString(Path.of("../amorphic-demo-env/addresses/stage-" + step + ".yaml"));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    static AddressTable table(String step) {
        return AddressTable.parse(text(step), step);
    }
}
