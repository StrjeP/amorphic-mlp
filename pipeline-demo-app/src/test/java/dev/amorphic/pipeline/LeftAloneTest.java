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

/** Act 2, slice 3: nobody chooses a way out, so the promise is broken; and what does come still counts. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class LeftAloneTest {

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
    void leftAloneThePromiseIsBrokenAndEveryBookThatComesGoesOnTheShelves() {
        untilTheWholesalerHasConfirmed();
        nights(8, 11);

        assertThat(promises.view(null).day()).isEqualTo("2027-02-12");
        assertThat(promise(null).state()).as("too few came, and Friday isn't over").isEqualTo("in_danger");
        assertThat(promises.proposals()).as("once the books are here it is too late to choose").isEmpty();
        nights(12, 12);
        assertThat(promise(null).state()).isEqualTo("breached");
        assertThat(promises.view(null).mornings().get(12).noticed()).singleElement().asString()
                .contains("not enough that we can use has come", "has been given up on");
        assertThat(received("bristol")).isEqualTo(40);
        assertThat(received("york")).isZero();

        nights(13, 22);
        assertThat(received("york")).as("late, and still ours").isEqualTo(40);
        assertThat(promise(null).state()).as("late is late").isEqualTo("breached");
    }
}
