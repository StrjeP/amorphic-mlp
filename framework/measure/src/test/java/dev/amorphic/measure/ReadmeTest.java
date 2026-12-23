package dev.amorphic.measure;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Keeps the example in README.md true: its freezer is measured here, and the page shows what the forecast says. */
class ReadmeTest {

    static final Address FREEZER = Address.parse("pkg:kitchen/freezer");

    @Test
    void thePageShowsWhatTheForecastSays() throws IOException {
        MeasurementLog log = new MeasurementLog(null);
        long[] loaves = {100, 108, 122, 128, 140};
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < loaves.length; i++) {
            Measurement m = new Measurement(FREEZER, "loaves", LocalDate.of(2027, 3, 1).plusDays(i), loaves[i]);
            log.append(m);
            out.append(m.on()).append("    ").append(m.amount()).append(" loaves\n");
        }
        Forecast f = Forecast.of(log.of(FREEZER, "loaves"), 14, 3).orElseThrow();
        out.append("\neach day:             ").append(Math.round(f.perDay())).append(" more")
                .append("\non 9 March:           ").append(f.on(LocalDate.of(2027, 3, 9))).append(" loaves")
                .append("\nno room for more on:  ").append(f.passes(200).orElseThrow());

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + out + "\n```");
    }
}
