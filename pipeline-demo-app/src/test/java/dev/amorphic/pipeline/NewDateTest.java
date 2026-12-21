package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Act 2, slice 3: the shops are given a new date to expect the books by, and the rest comes from the same wholesaler. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class NewDateTest {

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    NightlyRuns runs;
    @Autowired
    Books books;
    @Autowired
    Expectations expectations;
    @Autowired
    Shelves shelves;

    void nights(int from, int to) {
        for (int d = from; d <= to; d++) {
            assertThat(runs.run("2027-02-%02d".formatted(d)).failure()).isNull();
            assertThat(expectations.failure()).isNull();
        }
    }

    Expectations.Waited expectation(String day) {
        return expectations.view(day).asked().stream().filter(w -> w.what().startsWith("Enough of")).findFirst().orElseThrow();
    }

    void untilTheWholesalerHasConfirmed() {
        runs.run("2027-02-01");
        books.start();
        expectations.start();
        nights(2, 5);
        assertThat(expectations.approve("order-BK-017-1", "sam").refused()).isNull();
        nights(6, 7);
    }

    int received(String shop) {
        return shelves.view(null).shelves().stream().filter(s -> s.item().equals("BK-017") && s.shop().equals(shop))
                .findFirst().orElseThrow().received();
    }

    @Test
    void theExpectationIsRevisedToTheDayTheRestCanComeAndIsMetThen() throws IOException {
        untilTheWholesalerHasConfirmed();
        nights(8, 9);
        assertThat(expectations.proposals()).as("by Wednesday it is too late to buy elsewhere")
                .extracting(Governance.Proposal::id).containsExactly("new-date-BK-017-1");
        assertThat(expectations.proposals().get(0).state()).contains("too late to buy the rest elsewhere");

        assertThat(expectations.approve("new-date-BK-017-1", "sam").refused()).isNull();

        Expectations.Waited p = expectation(null);
        assertThat(p.on()).isEqualTo("2027-02-22");
        assertThat(p.danger()).isNull();
        assertThat(p.revised()).singleElement().satisfies(r -> {
            assertThat(r.start()).isEqualTo("2027-02-12T00:00:00Z");
            assertThat(r.by()).isEqualTo("sam");
            assertThat(r.why()).contains("160 of the 240", "Monday 22 February in place of Friday 12 February");
        });
        assertThat(expectation("2027-02-09").on()).as("what was expected then").isEqualTo("2027-02-12");
        assertThat(p.parts()).extracting(Expectations.Waited::on).containsExactly("2027-02-12", "2027-02-22");
        assertThat(p.parts().get(1).steps().get(0).says()).as("they have confirmed it already")
                .isEqualTo("80 copies, here on Monday 22 February");
        assertThat(records.resolve("post/the-other-wholesaler")).doesNotExist();

        nights(10, 12);
        assertThat(expectation(null).state()).as("the first part is here, and the expectation is not met yet").isEqualTo("waiting");
        assertThat(received("york")).isZero();
        assertThat(received("bristol")).isEqualTo(40);
        nights(13, 22);
        assertThat(expectation(null).state()).isEqualTo("met");
        assertThat(received("york")).isEqualTo(40);
        assertThat(Files.readString(records.resolve("open-expectations.jsonl"))).doesNotContain("given-up", "\"chased\",\"step\"");
    }
}
