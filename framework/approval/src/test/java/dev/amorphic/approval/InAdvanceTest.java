package dev.amorphic.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The kitchen again: the chef lets anyone order more flour from now on, while the recipe asks for the same flour. */
class InAdvanceTest {

    private static final Address FLOUR = Address.parse("pkg:kitchen/flour");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-22T09:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path dir;

    private Decisions log;
    private InAdvance inAdvance;

    @BeforeEach
    void open() {
        log = new FileDecisions(dir.resolve("decisions.jsonl"));
        inAdvance = new InAdvance(log, CLOCK, () -> "lunch");
    }

    @Test
    void holdsWhileTheSpecificationAndWhoWouldApproveAreTheSame() {
        inAdvance.give("order", FLOUR, "Sam", "chef", "strong white", "Order whenever it runs low.");
        InAdvance.Given g = inAdvance.given("order", FLOUR).orElseThrow();
        assertThat(g.holds("strong white", List.of("chef"))).isTrue();
        assertThat(g.holds("wholemeal", List.of("chef"))).as("the recipe changed").isFalse();
        assertThat(g.holds("strong white", List.of("pastry"))).as("someone else would approve now").isFalse();
        assertThat(log.all()).singleElement().satisfies(d -> {
            assertThat(d.how()).isEqualTo(Decision.IN_ADVANCE);
            assertThat(d.on()).isEqualTo("lunch");
        });
    }

    @Test
    void takenBackItIsAskedForAgain() {
        inAdvance.give("order", FLOUR, "Sam", "chef", "strong white", null);
        inAdvance.on("dinner").takeBack("order", FLOUR, "Kim", "Prices went up.");
        assertThat(inAdvance.held()).isEmpty();
        assertThat(InAdvance.given(log.all().get(1))).satisfies(g -> {
            assertThat(g.by()).isEqualTo("Kim");
            assertThat(g.as()).as("whom it was given for").isEqualTo("chef");
            assertThat(g.on()).isEqualTo("dinner");
            assertThat(g.held()).isFalse();
        });
        assertThatThrownBy(() -> inAdvance.takeBack("order", FLOUR, "Kim", null)).hasMessageContaining("nothing is approved");
    }

    @Test
    void givenAgainItKeepsItsPlace() {
        Address salt = Address.parse("pkg:kitchen/salt");
        inAdvance.give("order", FLOUR, "Sam", "chef", "strong white", null);
        inAdvance.give("order", salt, "Sam", "chef", "sea", null);
        inAdvance.give("order", FLOUR, "Sam", "chef", "wholemeal", null);
        assertThat(inAdvance.held()).extracting(InAdvance.Given::subject, InAdvance.Given::needs)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(FLOUR, "wholemeal"),
                        org.assertj.core.groups.Tuple.tuple(salt, "sea"));
    }
}
