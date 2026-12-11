package dev.amorphic.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Quality;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Neutral examples: a bakery's loaves on the shop's shelf, the live shelf and a shadow one beside it. */
class DeliveryLogTest {

    static final Address SHELF = Address.parse("pkg:location/shelf");
    static final Address LOAVES = Address.parse("pkg:schema/loaves@1.0");

    @TempDir
    Path dir;

    static Delivery bake(String environment, String day, int n, String content, String at) {
        Dataset loaves = new Dataset(Dataset.id("loaves", day, n), LOAVES, "trays/" + day + "/" + n,
                Dataset.hash(content));
        return new Delivery(SHELF, environment, day, loaves, Address.parse("pkg:outcome/bread@1.0"), "run-" + n,
                Instant.parse(day + "T" + at + ":00Z"),
                Quality.of(Quality.Fact.of(loaves.id().toString(), "baked", true, Map.of("loaves", 12L))));
    }

    @Test
    void aNameShowsTheLatestDeliveryInItsEnvironment() {
        DeliveryLog log = new DeliveryLog(dir.resolve("deliveries.jsonl"));
        log.append(bake(Delivery.LIVE, "2026-12-09", 1, "twelve white", "05:00"));
        log.append(bake(Delivery.LIVE, "2026-12-10", 1, "twelve white", "05:00"));
        log.append(bake(Delivery.SHADOW, "2026-12-10", 2, "twelve white", "05:10"));

        assertThat(log.shows(SHELF, Delivery.LIVE)).get().extracting(Delivery::cycle).isEqualTo("2026-12-10");
        assertThat(log.of(SHELF, Delivery.SHADOW, "2026-12-09")).isEmpty();
        assertThat(log.count("loaves", "2026-12-10")).isEqualTo(2);
        // Same content, two deliveries, two ids; the hash says they are the same loaves.
        Dataset live = log.of(SHELF, Delivery.LIVE, "2026-12-10").orElseThrow().dataset();
        Dataset shadow = log.of(SHELF, Delivery.SHADOW, "2026-12-10").orElseThrow().dataset();
        assertThat(live.id()).isNotEqualTo(shadow.id());
        assertThat(live.sameContent(shadow)).isTrue();
        assertThat(live.holds("twelve white".getBytes())).isTrue();
    }

    @Test
    void correctingAnEarlierDayLeavesTheNameOnTheLatest() {
        DeliveryLog log = new DeliveryLog(dir.resolve("deliveries.jsonl"));
        log.append(bake(Delivery.LIVE, "2026-12-09", 1, "twelve white", "05:00"));
        log.append(bake(Delivery.LIVE, "2026-12-10", 1, "twelve white", "05:00"));
        log.append(bake(Delivery.SHADOW, "2026-12-10", 2, "twelve white", "05:10"));
        // The 9th baked again beside the shelf, then put on it: the names still show the 10th.
        log.append(bake(Delivery.SHADOW, "2026-12-09", 3, "twelve brown", "09:00"));
        log.append(bake(Delivery.LIVE, "2026-12-09", 3, "twelve brown", "09:05"));

        assertThat(log.shows(SHELF, Delivery.LIVE)).get().extracting(Delivery::cycle).isEqualTo("2026-12-10");
        assertThat(log.shows(SHELF, Delivery.SHADOW)).get().extracting(Delivery::cycle).isEqualTo("2026-12-10");
        assertThat(log.of(SHELF, Delivery.LIVE, "2026-12-09")).get()
                .satisfies(d -> assertThat(d.dataset().holds("twelve brown".getBytes())).isTrue());
    }

    @Test
    void theLogIsReadBackAsItWasWritten() {
        Path file = dir.resolve("deliveries.jsonl");
        Delivery d = bake(Delivery.LIVE, "2026-12-10", 1, "twelve white", "05:00");
        new DeliveryLog(file).append(d);

        assertThat(new DeliveryLog(file).deliveries()).containsExactly(d);
    }

    @Test
    void idsAndLocationsHaveTheirShape() {
        assertThat(Dataset.id("loaves", "2026-12-10", 3)).hasToString("pkg:dataset/loaves?id=2026-12-10.3");
        assertThatThrownBy(() -> new Dataset(Address.parse("pkg:schema/loaves@1.0"), LOAVES, "x", "h"))
                .hasMessageContaining("pkg:dataset/<name>?id=<id>");
        assertThatThrownBy(() -> new Delivery(Address.parse("pkg:outcome/bread@1.0"), Delivery.LIVE, "d",
                bake(Delivery.LIVE, "2026-12-10", 1, "x", "05:00").dataset(), null, null, Instant.now(), null))
                .hasMessageContaining("pkg:location/<name>");
    }
}
