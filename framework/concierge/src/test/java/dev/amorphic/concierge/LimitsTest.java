package dev.amorphic.concierge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.catalogue.Room;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class LimitsTest {

    private static final Room OVEN = new Room(128_000_000, new BigDecimal("0.35"));
    private static final Optional<Duration> THREE_MINUTES = Optional.of(Duration.ofMinutes(3));

    @Test
    void exactlyTheLimitIsWithinIt() {
        assertThat(Limits.of("128 MB", "0.350", "3m").over(OVEN, THREE_MINUTES)).isEmpty();
        assertThat(Limits.NONE.over(OVEN, Optional.empty())).isEmpty();
    }

    @Test
    void eachThingPastItsLimitIsSaid() {
        assertThat(Limits.of("127 MB", null, null).over(OVEN, THREE_MINUTES))
                .containsExactly("needs 128 MB of memory, and you will allow 127 MB");
        assertThat(Limits.of(null, "0.3", null).over(OVEN, THREE_MINUTES))
                .containsExactly("needs 0.35 of a processor, and you will allow 0.3");
        assertThat(Limits.of(null, null, "90s").over(OVEN, THREE_MINUTES))
                .containsExactly("may take up to 3 minutes to start, and you will allow 1 minute and 30 seconds");
        assertThat(Limits.of("1 MB", "0.1", "1s").over(OVEN, THREE_MINUTES)).hasSize(3);
    }

    @Test
    void whatNobodyHasSaidIsNotWithinALimit() {
        assertThat(Limits.of(null, null, "1h").over(OVEN, Optional.empty()))
                .containsExactly("may take any time to start, since nobody has said how long, and you will allow 1 hour");
        assertThat(Limits.of("1 GB", null, null).over(OVEN, Optional.empty())).isEmpty();
    }

    @Test
    void onlyTheWaitCountsForSomethingSomebodyElseOwns() {
        assertThat(Limits.of("1 MB", "0.1", "2m").ofWaiting()).isEqualTo(Limits.of(null, null, "2m"));
    }

    @Test
    void aRequestKeepsThem() {
        Request asked = new Request(dev.amorphic.addressing.Address.parse("pkg:bakery/oven"), "baker");
        Limits limits = Limits.of("1 GB", null, null);
        assertThat(asked.limits()).isEqualTo(Limits.NONE);
        assertThat(asked.within(limits).accepting(Accept.NEW).limits()).isEqualTo(limits);
        assertThat(asked.accepting(Accept.NEW).within(limits).accept()).isEqualTo(Accept.NEW);
    }

    @Test
    void theyReadAsWords() {
        assertThat(Limits.of("1 GB", "2", "2m").inWords()).isEqualTo("1000 MB of memory, 2 processors, 2 minutes to start");
        assertThat(Limits.NONE.inWords()).isEmpty();
    }

    @Test
    void anythingElseIsNoLimit() {
        for (String[] wrong : new String[][] {{"100", null, null}, {"-1 MB", null, null}, {null, "half", null}, {null, "-1", null},
                {null, "0", null}, {null, "1e9", null}, {null, null, "2"}, {null, null, "0m"}, {null, null, "2 minutes"}}) {
            assertThatThrownBy(() -> Limits.of(wrong[0], wrong[1], wrong[2])).as(String.join(" ", java.util.Arrays.asList(wrong)
                    .stream().map(String::valueOf).toList())).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
