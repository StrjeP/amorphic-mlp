package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Act 2, slice 4: a night of the month was never run, so nothing goes out until it has been; and nothing was bought. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class VatMissingNightTest {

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

    void nights(int from, int to) {
        for (int d = from; d <= to; d++) {
            assertThat(runs.run("2027-02-%02d".formatted(d)).failure()).isNull();
            assertThat(promises.failure()).isNull();
        }
    }


    @Test
    void halfAMonthIsNeverSentAndFiguresThatAreRightComeBackOnce() {
        runs.run("2027-02-01");
        books.start();
        promises.start();
        nights(2, 26);
        nights(28, 28);

        assertThat(promises.view(null).mornings().get(28).noticed()).singleElement().asString()
                .contains("can't go to the accountant", "2027-02-27");
        assertThat(promises.vat().missing()).containsExactly("2027-02-27");
        assertThat(promises.vat().state()).isEqualTo("waiting");
        assertThat(records.resolve("post/the-accountant")).doesNotExist();

        nights(27, 27);
        promises.mornings("2027-03-08");
        assertThat(promises.failure()).isNull();
        assertThat(promises.vat().sent()).isEqualTo("2027-03-02");
        assertThat(promises.vat().sentBack()).isEmpty();
        assertThat(promises.vat().state()).isEqualTo("met");
        assertThat(promises.vat().lines()).hasSize(6).allSatisfy(l -> assertThat(l.purchases()).isEqualTo("0.00"));
    }
}
