package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.delivery.DeliveryLog;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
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
 * Act 2, slice 6: a book is ordered on Friday 19 February and withdrawn by its supplier on Monday the 22nd. The graph of
 * the present has everything it touches, and the order is cancelled before it is sent.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PresentTest {

    static final String ORDER = "expectation/purchase-order/BK-040-1";
    static final String SHOPS = "expectation/shelves-stocked/BK-040-2027-02-26";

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
    Present present;
    @Autowired
    DeliveryLog log;

    void nights(int from, int to) {
        for (int d = from; d <= to; d++) {
            assertThat(runs.run("2027-02-%02d".formatted(d)).failure()).isNull();
            assertThat(expectations.failure()).isNull();
        }
    }

    static Stream<JsonNode> each(JsonNode list) {
        return StreamSupport.stream(list.spliterator(), false);
    }

    JsonNode node(String id) {
        return each(present.graph().path("nodes")).filter(n -> n.path("id").asText().equals(id)).findFirst().orElseThrow();
    }

    /** What {@code id} rests on, and what would become of it without each. */
    List<String> restsOn(String id) {
        return each(present.graph().path("edges")).filter(e -> e.path("source").asText().equals(id))
                .map(e -> e.path("target").asText() + " " + e.path("gone").asText()).sorted().toList();
    }

    static List<String> posted() throws Exception {
        try (Stream<Path> files = Files.list(records.resolve("post/the-wholesaler/to"))) {
            return files.map(f -> f.getFileName().toString()).filter(n -> n.contains("BK-040")).sorted().toList();
        }
    }

    @Test
    @Order(1)
    void thereIsNothingToAskAboutBeforeTheFirstMorning() {
        assertThatThrownBy(present::graph).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no morning yet");
    }

    @Test
    @Order(2)
    void aBookOnOrderIsRestedOnByItsOrderItsShelvesAndTheMonthSoFar() {
        runs.run("2027-02-01");
        books.start();
        expectations.start();
        nights(2, 18);
        assertThat(expectations.approve("order-BK-040-1", "sam").refused()).isNull();

        assertThat(restsOn(ORDER)).containsExactly("book/BK-040 breaks", "who/the-wholesaler breaks");
        assertThat(restsOn(SHOPS)).containsExactly(ORDER + " breaks");
        assertThat(node(ORDER).path("open").asBoolean()).isTrue();
        assertThat(node("book/BK-040").has("note")).isFalse();
        assertThat(restsOn("data/sales-by-book/2027-02")).contains("book/BK-040 done", "outcome/sales-by-book breaks");
        assertThat(restsOn("outcome/shelves-stocked")).contains("data/shelves breaks", "outcome/purchase-order breaks",
                "outcome/quick-order goes-on");
        // Every edge joins two things there are, or the tool would refuse it.
        List<String> ids = each(present.graph().path("nodes")).map(n -> n.path("id").asText()).toList();
        assertThat(ids).doesNotHaveDuplicates();
        assertThat(each(present.graph().path("edges"))).allSatisfy(e -> assertThat(ids)
                .contains(e.path("source").asText(), e.path("target").asText()));
    }

    @Test
    @Order(3)
    void withdrawnWhileOnOrderCancellingIsProposed() {
        assertThat(expectations.proposals()).noneMatch(p -> p.kind().equals(Orders.CANCEL));
        nights(19, 21);

        assertThat(node("book/BK-040").path("note").asText()).isEqualTo("Quillmark withdrew it, by its list for Monday 22 February");
        assertThat(node(ORDER).path("action").asText()).isEqualTo("the governor proposes cancel-BK-040-1");
        assertThat(expectations.proposals()).filteredOn(p -> p.kind().equals(Orders.CANCEL)).singleElement().satisfies(p -> {
            assertThat(p.id()).isEqualTo("cancel-BK-040-1");
            assertThat(p.why()).contains("Quillmark has withdrawn A Second Orchard");
        });
    }

    @Test
    @Order(4)
    void cancelledItIsCalledOffAndNoBooksCome() throws Exception {
        assertThat(expectations.approve("cancel-BK-040-1", "sam").refused()).isNull();
        assertThat(expectations.approve("cancel-BK-040-1", "sam").refused()).as("only once").isNotNull();
        assertThat(posted()).containsExactly("2027-02-19-order-BK-040-1.csv", "2027-02-22-cancel-BK-040-1-rest.txt",
                "2027-02-22-cancel-BK-040-1.txt");
        assertThat(node(ORDER).path("state").asText()).isEqualTo("called off, since Quillmark withdrew it");
        assertThat(node(SHOPS).path("open").asBoolean()).isFalse();
        assertThat(restsOn(SHOPS)).containsExactly(ORDER + " done");

        nights(22, 28);
        assertThat(Files.exists(records.resolve("post/the-wholesaler/from/BK-040-1-sent.csv"))).isFalse();
        assertThat(log.deliveries()).noneMatch(d -> d.location().equals(Orders.GOODS_IN) && d.cycle().startsWith("BK-040"));
        assertThat(expectations.view(null).mornings()).allSatisfy(m -> assertThat(m.noticed())
                .noneMatch(n -> n.contains("A Second Orchard")));
        assertThat(expectations.proposals()).as("and it isn't bought again").noneMatch(p -> p.id().contains("BK-040"));
        assertThat(node("data/sales-by-book/2027-02").path("label").asText()).isEqualTo("February's sales by book");
        assertThat(restsOn("data/sales-by-book/2027-02")).contains("outcome/sales-by-book done");
    }
}
