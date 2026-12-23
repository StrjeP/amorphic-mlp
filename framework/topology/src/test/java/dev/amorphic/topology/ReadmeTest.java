package dev.amorphic.topology;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.InstanceRef;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Keeps the example in README.md true: its three days are recorded here, and the page shows what the record says. */
class ReadmeTest {

    static final InstanceRef KITCHEN = new InstanceRef("kitchen", Address.parse("pkg:kitchen/app@1.0"), null);

    static Topology.Role role(String step, String version, String instance) {
        Address used = Address.parse("pkg:kitchen/" + step + "@" + version);
        return new Topology.Role(step, "serve", Address.parse("pkg:kitchen/" + step + "@1.*"), used, "local", null,
                new InstanceRef(instance, used, null), false);
    }

    @Test
    void thePageShowsWhatTheRecordSays() throws IOException {
        TopologyLog log = TopologyLog.inMemory();
        Topology usual = new Topology("bread", KITCHEN, List.of(role("mix", "1.0", "mixer-1"), role("bake", "1.0", "oven-1")));
        Topology changed = new Topology("bread", KITCHEN, List.of(role("mix", "1.0", "mixer-1"), role("bake", "1.1", "oven-2")));

        String days = String.join("\n",
                day(log, "Monday", usual, "2027-03-01"),
                day(log, "Tuesday", usual, "2027-03-02"),
                day(log, "Wednesday", changed, "2027-03-03"));
        assertThat(log.topologies(Address.parse("pkg:topology/bread"))).as("two shapes, three days").hasSize(2);
        assertThat(log.calls(usual.address())).hasSize(2);

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + days + "\n```");
    }

    /** Records the day's run, and shows what was recorded; the page has only the start of the fingerprint. */
    static String day(TopologyLog log, String name, Topology shape, String date) {
        Address recorded = log.record(shape, "e-" + name, List.of(), 1, Instant.parse(date + "T05:00:00Z"));
        StringBuilder out = new StringBuilder(name + ": " + recorded.toString().substring(0, "pkg:topology/bread?hash=".length() + 8) + "...");
        log.topology(recorded).orElseThrow().roles().forEach(r -> out.append("\n    ").append(r.step()).append(": asked for ")
                .append(r.requested()).append(", used ").append(r.resolved()).append(", and ")
                .append(r.instance().identity()).append(" answered"));
        return out.toString();
    }
}
