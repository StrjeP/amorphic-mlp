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

/** Act 2, slice 3: the shops are given a new date for the promise, and the rest comes from the same wholesaler. */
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
    Promises promises;
    @Autowired
    Shelves shelves;

    void nights(int from, int to) {
        for (int d = from; d <= to; d++) {
            assertThat(runs.run("2027-02-%02d".formatted(d)).failure()).isNull();
            assertThat(promises.failure()).isNull();
        }
    }

    Promises.Waited promise(String day) {
        return promises.view(day).asked().stream().filter(w -> w.what().startsWith("Enough of")).findFirst().orElseThrow();
    }

    void untilTheWholesalerHasConfirmed() {
        runs.run("2027-02-01");
        books.start();
        promises.start();
        nights(2, 5);
        assertThat(promises.approve("order-BK-017-1", "sam").refused()).isNull();
        nights(6, 7);
    }

    int received(String shop) {
        return shelves.view(null).shelves().stream().filter(s -> s.item().equals("BK-017") && s.shop().equals(shop))
                .findFirst().orElseThrow().received();
    }

    @Test
    void thePromiseIsRevisedToTheDayTheRestCanComeAndIsKeptThen() throws IOException {
        untilTheWholesalerHasConfirmed();
        nights(8, 9);
        assertThat(promises.proposals()).as("by Wednesday it is too late to buy elsewhere")
                .extracting(Governance.Proposal::id).containsExactly("new-date-BK-017-1");
        assertThat(promises.proposals().get(0).state()).contains("too late to buy the rest elsewhere");

        assertThat(promises.approve("new-date-BK-017-1", "sam").refused()).isNull();

        Promises.Waited p = promise(null);
        assertThat(p.on()).isEqualTo("2027-02-22");
        assertThat(p.danger()).isNull();
        assertThat(p.revised()).singleElement().satisfies(r -> {
            assertThat(r.start()).isEqualTo("2027-02-12T00:00:00Z");
            assertThat(r.by()).isEqualTo("sam");
            assertThat(r.why()).contains("160 of the 240", "Monday 22 February in place of Friday 12 February");
        });
        assertThat(promise("2027-02-09").on()).as("what was promised then").isEqualTo("2027-02-12");
        assertThat(p.parts()).extracting(Promises.Waited::on).containsExactly("2027-02-12", "2027-02-22");
        assertThat(p.parts().get(1).steps().get(0).says()).as("they have confirmed it already")
                .isEqualTo("80 copies, here on Monday 22 February");
        assertThat(records.resolve("post/the-other-wholesaler")).doesNotExist();

        nights(10, 12);
        assertThat(promise(null).state()).as("the first part is here, and the promise is not kept yet").isEqualTo("waiting");
        assertThat(received("york")).isZero();
        assertThat(received("bristol")).isEqualTo(40);
        nights(13, 22);
        assertThat(promise(null).state()).isEqualTo("met");
        assertThat(received("york")).isEqualTo(40);
        assertThat(Files.readString(records.resolve("open-expectations.jsonl"))).doesNotContain("given-up", "\"chased\",\"step\"");
    }
}
