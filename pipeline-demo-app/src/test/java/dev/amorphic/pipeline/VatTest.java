package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import dev.amorphic.expectation.Work;
import dev.amorphic.expectation.OpenExpectations;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Act 2, slice 4: February goes out to the accountant, comes back worked from the wrong total, and is put right. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class VatTest {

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

    void nights(int from, int to) {
        for (int d = from; d <= to; d++) {
            assertThat(runs.run("2027-02-%02d".formatted(d)).failure()).isNull();
            assertThat(expectations.failure()).isNull();
        }
    }


    @Autowired
    Vat vat;
    @Autowired
    OpenExpectations open;
    @Autowired
    dev.amorphic.pipeline.data.DatasetStore store;

    private static List<String> posted() throws IOException {
        try (Stream<Path> to = Files.list(records.resolve("post/the-accountant/to"))) {
            return to.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    private Expectations.Waited expectation() {
        return expectations.view(null).asked().stream().filter(w -> w.what().equals("February's VAT figures")).findFirst().orElseThrow();
    }

    private Vat.Line line(String shop) {
        return expectations.vat().lines().stream().filter(l -> l.shop().equals(shop)).findFirst().orElseThrow();
    }

    @Test
    void whatComesBackIsHeldToWhatWeSentAndPublishedWithBothNames() throws IOException {
        runs.run("2027-02-01");
        books.start();
        expectations.start();
        nights(2, 5);
        assertThat(expectations.approve("order-BK-017-1", "sam").refused()).isNull();
        nights(6, 7);
        assertThat(expectations.approve("buy-elsewhere-BK-017-1", "sam").refused()).isNull();
        nights(8, 27);
        assertThat(expectations.vat().month()).as("February isn't over").isNull();
        assertThatThrownBy(() -> expectations.mornings("2027-03-02")).hasMessageContaining("2027-02-28: run it first");

        nights(28, 28);
        assertThat(posted()).containsExactly("2027-03-01-purchases-2027-02.csv", "2027-03-01-sales-2027-02.csv");
        String sent = Files.readString(records.resolve("post/the-accountant/to/2027-03-01-purchases-2027-02.csv"));
        assertThat(sent.lines().skip(1)).hasSize(6).filteredOn(l -> l.contains(",40,39,")).hasSize(1);
        assertThat(sent).contains(",BK-017-2,BK-017,book,5.99,40,40,239.60");
        // Worked out apart from the app, from the shops' files.
        assertThat(line("york").sales()).isEqualTo("109147.29");
        assertThat(line("york").toPay()).as("we never work it out").isNull();
        assertThat(expectation().on()).isEqualTo("2027-03-31");
        assertThat(expectation().parts().get(0).steps().get(0).by()).isEqualTo("2027-03-03T18:00:00Z");

        expectations.mornings("2027-03-05");
        assertThat(expectations.failure()).isNull();
        assertThat(expectation().parts().get(0).steps().get(0).says()).isEqualTo("they expect to be done on Friday 5 March");
        assertThat(expectation().state()).as("what came wasn't worked from what we sent").isEqualTo("waiting");
        assertThat(expectation().parts().get(0).work().state()).as("the work failed, and there is time to put it right")
                .isEqualTo(Work.State.FAILED);
        assertThat(expectations.vat().published()).isNull();
        assertThat(expectations.vat().sentBack()).singleElement().asString()
                .contains("the purchases are £191.60 where we sent £186.81").doesNotContain(";");
        assertThat(Files.readString(records.resolve("post/the-accountant/to/2027-03-05-refused-vat-2027-02.txt")))
                .contains("£186.81");

        expectations.mornings("2027-03-09");
        assertThat(expectation().state()).isEqualTo("met");
        assertThat(expectations.stories("vat figures")).hasSize(1);
        assertThat(expectations.stories("2027-02")).filteredOn(t -> t.of() != null && t.of().equals("the accountant")).singleElement()
                .satisfies(t -> {
                    assertThat(t.days()).extracting(Expectations.Then::day, d -> d.work().state()).containsExactly(
                            org.assertj.core.groups.Tuple.tuple("2027-03-01", Work.State.STARTED),
                            org.assertj.core.groups.Tuple.tuple("2027-03-02", Work.State.RUNNING),
                            org.assertj.core.groups.Tuple.tuple("2027-03-05", Work.State.FAILED),
                            org.assertj.core.groups.Tuple.tuple("2027-03-09", Work.State.SUCCESS));
                    assertThat(t.days().get(3).work().tries()).isEqualTo(2);
                });
        assertThat(expectations.stories("a unicorn")).isEmpty();
        assertThat(line("york").toPay()).as("owed: 2838.75 of cards, less 618.00 paid elsewhere").isEqualTo("-144.87");
        assertThat(expectations.vat().lines()).filteredOn(l -> l.toPay().startsWith("-")).extracting(Vat.Line::shop)
                .containsExactly("glasgow", "york");
        assertThat(store.read("vat/2027-02/figures.csv").table().text().lines().toList().get(1)).contains(",stock,").endsWith(",the accountant");
        assertThat(expectations.view(null).ours()).as("no shop sent files for the night of the 8th").isEmpty();
        assertThat(expectations.view("2027-03-05").asked()).filteredOn(w -> w.what().contains("VAT"))
                .extracting(Expectations.Waited::state).containsExactly("waiting");

        long events = open.events().size();
        List<String> before = posted();
        vat.send(LocalDate.parse("2027-03-09"));
        vat.takeIn(Expectations.lookedAt(LocalDate.parse("2027-03-09")));
        assertThat(open.events()).as("done again, nothing happens twice").hasSize((int) events);
        assertThat(posted()).isEqualTo(before);
    }
}
