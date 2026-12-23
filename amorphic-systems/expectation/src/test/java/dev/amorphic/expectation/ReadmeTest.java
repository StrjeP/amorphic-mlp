package dev.amorphic.expectation;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.envelope.Quality;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Keeps the example in README.md true: the expectation on the page is read, and must judge the day as the page says. */
class ReadmeTest {

    static Instant at(String time) {
        return Instant.parse("2027-03-06T" + time + ":00Z");
    }

    static Expectation.Arrival cake(String time, boolean iced) {
        return new Expectation.Arrival(at(time), Quality.of(Quality.Fact.of("the cake", "iced", iced, Map.of())));
    }

    @Test
    void theExpectationOnThePageJudgesTheDayAsThePageSays() throws IOException {
        String page = Files.readString(Path.of("README.md"));
        String json = page.substring(page.indexOf("```json\n") + 8);
        Expectation cake = Expectation.read(new ObjectMapper().readTree(json.substring(0, json.indexOf("```"))));

        String day = String.join("\n",
                "09:00, no cake yet" + stands(cake, null, "09:00"),
                "12:30, still no cake" + stands(cake, null, "12:30"),
                "15:00, still no cake" + stands(cake, null, "15:00"),
                "or it came at 11:00, iced" + stands(cake, cake("11:00", true), "11:00"),
                "or it came at 11:00, with no icing" + stands(cake, cake("11:00", false), "11:00"));

        assertThat(page).contains("```text\n" + day + "\n```");
    }

    static String stands(Expectation cake, Expectation.Arrival arrival, String now) {
        Expectation.Verdict v = cake.judge(at("08:00"), ZoneOffset.UTC, arrival, at(now));
        return "\n    " + v.state().name().toLowerCase() + ": " + String.join("; ", v.reasons())
                + (v.actions().isEmpty() ? "" : "\n    to do: "
                        + v.actions().stream().map(Action::word).collect(Collectors.joining(", ")));
    }
}
