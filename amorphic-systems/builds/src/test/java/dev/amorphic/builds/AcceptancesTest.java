package dev.amorphic.builds;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Leaving a greeter running for a while, though its phrasebook has a fault. */
class AcceptancesTest {

    private final LocalDate friday = LocalDate.of(2027, 3, 5);

    private Acceptance until(LocalDate until) {
        return new Acceptance("rude-words", "greeter", "abc", "it may be rude to somebody", "Ann", friday, until);
    }

    @Test
    void itHoldsToItsLastDayForThatBuildOnlyAndThenEndsByItself() {
        var accepted = new Acceptances(null, 14);
        accepted.accept(until(friday.plusDays(7)));

        assertThat(accepted.holding("rude-words", "greeter", "abc", friday.plusDays(7))).isPresent();
        assertThat(accepted.holding("rude-words", "greeter", "abc", friday.plusDays(8))).isEmpty();
        assertThat(accepted.holding("rude-words", "greeter", "def", friday)).as("another build").isEmpty();
        assertThat(accepted.holding("other", "greeter", "abc", friday)).as("another notice").isEmpty();
        assertThat(accepted.of("rude-words", "greeter", "abc")).as("what was accepted is kept").hasSize(1);
    }

    @Test
    void itNeedsSomebodyARiskAndADateNotTooFarOff() {
        var accepted = new Acceptances(null, 14);

        assertThatThrownBy(() -> accepted.accept(until(friday.plusDays(15)))).hasMessageContaining("14 days at most");
        assertThatThrownBy(() -> until(friday)).hasMessageContaining("later day");
        assertThatThrownBy(() -> new Acceptance("rude-words", "greeter", "abc", "it may be rude", " ", friday,
                friday.plusDays(1))).hasMessageContaining("by name");
        assertThatThrownBy(() -> new Acceptance("rude-words", "greeter", "abc", "", "Ann", friday,
                friday.plusDays(1))).hasMessageContaining("must be said");
    }

    @Test
    void itIsReadBack(@TempDir Path folder) {
        new Acceptances(folder.resolve("accepted.jsonl"), 14).accept(until(friday.plusDays(7)));

        assertThat(new Acceptances(folder.resolve("accepted.jsonl"), 14).of("rude-words", "greeter", "abc"))
                .containsExactly(until(friday.plusDays(7)));
    }
}
