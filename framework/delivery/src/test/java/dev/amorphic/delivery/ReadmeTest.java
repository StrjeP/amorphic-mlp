package dev.amorphic.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Keeps the example in README.md true: the deliveries it describes are made here, and the page shows what the log says. */
class ReadmeTest {

    static final Address SHELF = Address.parse("pkg:location/shelf");

    final DeliveryLog log = DeliveryLog.inMemory();

    Delivery deliver(String environment, String day, String loaves, String at) {
        Dataset made = new Dataset(Dataset.id("loaves", day, log.count("loaves", day) + 1),
                Address.parse("pkg:schema/loaves@1.0"), "trays/" + day, Dataset.hash(loaves));
        Delivery delivery = new Delivery(SHELF, environment, day, made, Address.parse("pkg:outcome/bread@1.0"), null,
                Instant.parse(at + ":00Z"), null);
        log.append(delivery);
        return delivery;
    }

    String shelf(String when) {
        return when + log.shows(SHELF, Delivery.LIVE).orElseThrow().dataset().id();
    }

    @Test
    void thePageShowsWhatTheLogSays() throws IOException {
        deliver(Delivery.LIVE, "2027-03-01", "twelve white", "2027-03-01T05:00");
        String monday = shelf("on Monday the shelf shows:       ");

        Delivery live = deliver(Delivery.LIVE, "2027-03-02", "twelve brown", "2027-03-02T05:00");
        Delivery trial = deliver(Delivery.SHADOW, "2027-03-02", "twelve brown", "2027-03-02T05:10");
        String tuesday = shelf("on Tuesday it shows:             ");
        String same = "the new baker's are the same:    " + (live.dataset().sameContent(trial.dataset()) ? "yes" : "no");

        deliver(Delivery.LIVE, "2027-03-01", "eleven white", "2027-03-02T09:00");
        String corrected = shelf("Monday's put right, it shows:    ");
        String recorded = "deliveries recorded:             " + log.deliveries().size();

        assertThat(Files.readString(Path.of("README.md")))
                .contains("```text\n" + String.join("\n", monday, tuesday, same, corrected, recorded) + "\n```");
    }
}
