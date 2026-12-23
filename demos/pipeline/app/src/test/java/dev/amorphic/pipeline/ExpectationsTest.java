package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.delivery.DeliveryLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Act 2, slice 1: the suppliers' weekly lists, asked for and waited for. Quillmark's list for 8 February doesn't come
 * until it is chased. The people outside are played by the real program.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ExpectationsTest {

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

    @Autowired
    DeliveryLog log;

    Expectations.Waited list(String on, String day) {
        return expectations.view(day).asked().stream().filter(w -> w.on().equals(on)).findFirst().orElseThrow();
    }

    Expectations.Waited quillmark(String on, String day) {
        return list(on, day).parts().stream().filter(p -> p.of().equals("Quillmark")).findFirst().orElseThrow();
    }

    static List<String> posted(String folder) throws IOException {
        Path dir = records.resolve("post").resolve(folder);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(f -> f.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    @Order(1)
    void nothingIsAskedOfAnyoneUntilTheBooksAreStarted() {
        runs.run("2027-02-01");

        assertThat(expectations.view(null).day()).isNull();
        assertThat(records.resolve("post")).doesNotExist();
        assertThatThrownBy(() -> expectations.view("2027-02-02")).hasMessageContaining("no morning yet");
    }

    @Test
    @Order(2)
    void bothListsComeOnTheFirstMondayAndTheExpectationIsMet() {
        books.start();
        assertThat(expectations.start()).hasSize(13);
        assertThat(expectations.failure()).isNull();

        Expectations.Waited first = list("2027-02-01", null);
        assertThat(first.what()).isEqualTo("The book list is current");
        assertThat(first.state()).isEqualTo("met");
        assertThat(first.parts()).hasSize(2).allSatisfy(p -> assertThat(p.state()).isEqualTo("met"));
        assertThat(expectations.view(null).ours()).extracting(Expectations.Ours::state).containsExactly("met", "met");
        assertThat(expectations.start()).as("started again, nothing is published twice").isEmpty();

        BookList.View list = expectations.bookList(null);
        assertThat(list.added()).isEqualTo(3);
        assertThat(list.withdrawn()).isEqualTo(1);
        assertThat(list.books()).filteredOn(b -> b.item().equals("BK-043")).singleElement()
                .satisfies(b -> assertThat(b.withdrawn()).isEqualTo("2027-02-01"));
        assertThat(expectations.bookList(null).onSale()).isEqualTo(400 + 3 - 1);
    }

    @Test
    @Order(3)
    void aListThatDoesNotComeIsNoticedChasedAndNamedWhileTheNightsGoOn() throws IOException {
        // Nights skipped in between still have their mornings.
        NightlyRuns.RunRecord report = runs.run("2027-02-08");

        assertThat(report.failure()).isNull();
        assertThat(expectations.failure()).isNull();
        assertThat(expectations.view(null).day()).isEqualTo("2027-02-09");
        assertThat(list("2027-02-08", "2027-02-08").state()).as("on the Monday, still in time").isEqualTo("waiting");
        Expectations.Waited late = list("2027-02-08", null);
        assertThat(late.state()).isEqualTo("chasing");
        assertThat(late.reasons()).containsExactly("Quillmark's list");
        assertThat(late.since()).isEqualTo("2027-02-09T06:00:00Z");
        List<Expectations.Morning> mornings = expectations.view(null).mornings();
        assertThat(mornings.get(mornings.size() - 1).noticed())
                .containsExactly("Quillmark's list for Monday 8 February hasn't come, so Quillmark has been chased");
        assertThat(posted("quillmark/to")).containsExactly("2027-02-09-chase-2027-02-08.txt");
        assertThat(Files.readString(records.resolve("post/quillmark/to/2027-02-09-chase-2027-02-08.txt")))
                .isEqualTo("Your list for Monday 8 February hasn't come. We need it by Friday 12 February 06:00.\n");
        assertThat(posted("tern-and-thistle/to")).isEmpty();
    }

    @Test
    @Order(4)
    void lastWeeksListIsUsedAndSaidToBeSo() {
        assertThat(expectations.bookList(null).lists()).containsExactlyInAnyOrder(
                new BookList.From("Tern and Thistle", "2027-02-08"), new BookList.From("Quillmark", "2027-02-01"));
        assertThat(shelves.view(null).lists()).contains(new BookList.From("Quillmark", "2027-02-01"));
    }

    @Test
    @Order(5)
    void itComesTwoDaysAfterTheChaseAndMeetsTheExpectation() {
        runs.run("2027-02-09");
        assertThat(quillmark("2027-02-08", null).state()).isEqualTo("chasing");
        runs.run("2027-02-10");

        assertThat(quillmark("2027-02-08", null).since()).isEqualTo("2027-02-11T05:00:00Z");
        assertThat(list("2027-02-08", null).state()).isEqualTo("met");
        assertThat(list("2027-02-08", "2027-02-10").state()).as("and looking back, it was late").isEqualTo("chasing");
        assertThat(expectations.bookList(null).lists()).allSatisfy(f -> assertThat(f.asOf()).isEqualTo("2027-02-08"));
        assertThat(expectations.bookList("2027-02-10").lists()).contains(new BookList.From("Quillmark", "2027-02-01"));
        assertThat(log.deliveries()).filteredOn(d -> d.location().toString().contains("quillmark")).hasSize(2);
    }

    @Test
    @Order(6)
    void whatCannotBeUsedIsSentBackAndChangesNothing() throws IOException {
        // Tern and Thistle's next list withdraws a book of Quillmark's. It is there before theirs would be posted.
        Path bad = records.resolve("post/tern-and-thistle/from/2027-02-15.csv");
        Files.writeString(bad, "item,title,kind,price,change\nBK-040,A Second Orchard,book,8.99,withdrawn\n");
        Files.setLastModifiedTime(bad, FileTime.from(java.time.Instant.parse("2027-02-15T05:00:00Z")));
        runs.run("2027-02-15");

        Expectations.Waited tern = list("2027-02-15", null).parts().stream().filter(p -> p.of().startsWith("Tern")).findFirst()
                .orElseThrow();
        assertThat(tern.state()).isEqualTo("chasing");
        assertThat(tern.reasons().get(0)).isEqualTo("what came doesn't meet it: row 1: BK-040 is Quillmark's");
        assertThat(posted("tern-and-thistle/to")).contains("2027-02-15-refused-2027-02-15.txt");
        assertThat(expectations.bookList(null).books()).filteredOn(b -> b.item().equals("BK-040")).singleElement()
                .satisfies(b -> assertThat(b.withdrawn()).isNull());

        // A better one is another file, and nothing that came is changed.
        Path good = records.resolve("post/tern-and-thistle/from/2027-02-15-2.csv");
        Files.writeString(good, "item,title,kind,price,change\nBK-364,Notes from a Slow Train,book,9.99,new\n");
        Files.setLastModifiedTime(good, FileTime.from(java.time.Instant.parse("2027-02-17T05:00:00Z")));
        runs.run("2027-02-16");
        assertThat(list("2027-02-15", null).state()).isEqualTo("met");
    }

    @Test
    @Order(7)
    void startedAgainFromItsRecordsItSaysTheSame() {
        Expectations.View before = expectations.view(null);
        expectations.afterNight("2027-02-16"); // a night run twice has one morning
        assertThat(expectations.view(null)).isEqualTo(before);
        assertThatThrownBy(() -> expectations.view("2027-03-20")).hasMessageContaining("the latest morning is 2027-02-17");
        assertThatThrownBy(() -> expectations.view("monday")).hasMessageContaining("isn't a day");
    }
}
