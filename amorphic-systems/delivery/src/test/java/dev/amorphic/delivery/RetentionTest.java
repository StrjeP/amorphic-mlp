package dev.amorphic.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.delivery.Retention.Allows;
import java.time.LocalDate;
import java.time.Period;
import org.junit.jupiter.api.Test;

/** A bakery's papers: its accounts, its recipes, and the day's list, which is copied from the order book. */
class RetentionTest {

    private static final LocalDate MADE = LocalDate.of(2026, 1, 10);

    private static Retention read(String json) throws Exception {
        return Retention.read(new ObjectMapper().readTree(json));
    }

    @Test
    void accountsStayQuickThenMayMoveAndAreDeletedOnlyAfterTheirYears() throws Exception {
        Retention accounts = read("{\"keep\": \"P7Y\", \"quick\": \"P90D\"}");

        assertThat(accounts.allows(MADE, MADE)).isEqualTo(Allows.STAY);
        assertThat(accounts.allows(MADE, MADE.plusDays(89))).isEqualTo(Allows.STAY);
        assertThat(accounts.allows(MADE, MADE.plusDays(90))).isEqualTo(Allows.MOVE);
        assertThat(accounts.allows(MADE, MADE.plusYears(7).minusDays(1))).isEqualTo(Allows.MOVE);
        assertThat(accounts.allows(MADE, MADE.plusYears(7))).isEqualTo(Allows.DELETE);
    }

    @Test
    void dataThatDoesNotSayIsQuickAsLongAsItIsKept() throws Exception {
        Retention list = read("{\"keep\": \"P7D\", \"rebuild\": {\"from\": [\"pkg:dataset/order-book\"]}}");

        assertThat(list.quick()).isEqualTo(Period.ofDays(7));
        assertThat(list.allows(MADE, MADE.plusDays(6))).isEqualTo(Allows.STAY);
        assertThat(list.allows(MADE, MADE.plusDays(7))).isEqualTo(Allows.DELETE);
        assertThat(list.rebuild()).containsExactly(Address.parse("pkg:dataset/order-book"));
    }

    @Test
    void whatIsAlwaysKeptIsNeverDeleted() throws Exception {
        assertThat(read("{\"keep\": \"always\"}").allows(MADE, MADE.plusYears(500))).isEqualTo(Allows.STAY);
        assertThat(read("{\"keep\": \"always\", \"quick\": \"P1Y\"}").allows(MADE, MADE.plusYears(500)))
                .isEqualTo(Allows.MOVE);
    }

    @Test
    void itCannotBeQuickForLongerThanItIsKept() {
        assertThatThrownBy(() -> read("{\"keep\": \"P7D\", \"quick\": \"P1M\"}")).hasMessageContaining("longer than it is kept");
        assertThatThrownBy(() -> read("{\"keep\": \"P7D\", \"quick\": \"always\"}")).hasMessageContaining("longer than it is kept");
        assertThatThrownBy(() -> read("{\"keep\": \"a week\"}")).hasMessageContaining("a period such as P7Y");
    }

    @Test
    void aReaderNeedsAnItemForAsLongAsItSays() throws Exception {
        var reads = Reads.read(new ObjectMapper().readTree("""
                {"datasets": [{"dataset": "pkg:dataset/day-list", "for": "P1D"},
                              {"dataset": "pkg:dataset/recipes", "for": "always"}]}"""));

        assertThat(reads.get(0).needs(MADE, MADE)).isTrue();
        assertThat(reads.get(0).needs(MADE, MADE.plusDays(1))).isFalse();
        assertThat(reads.get(1).needs(MADE, MADE.plusYears(50))).isTrue();
    }

    @Test
    void itReadsBackAsItWasWritten() throws Exception {
        Retention r = read("{\"keep\": \"always\", \"quick\": \"P90D\", \"rebuild\": {\"from\": [\"pkg:dataset/order-book\"]}}");

        assertThat(Retention.read(r.json())).isEqualTo(r);
    }
}
