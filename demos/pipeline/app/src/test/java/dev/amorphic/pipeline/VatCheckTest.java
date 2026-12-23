package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.envelope.Quality;
import dev.amorphic.pipeline.data.Table;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** What the accountant's figures are held to: the totals we sent, and their own sums. Never the VAT. */
class VatCheckTest {

    private static final String COLUMNS = "shop,sales,purchases,vat_on_sales,vat_on_costs,to_pay\n";
    private static final Map<String, BigDecimal[]> SENT = Map.of("york", totals("600.00", "50.00"),
            "leeds", totals("120.00", "0.00"));

    private static BigDecimal[] totals(String sales, String purchases) {
        return new BigDecimal[] {new BigDecimal(sales), new BigDecimal(purchases)};
    }

    private static Vat.Checked check(String rows) {
        return Vat.check("figures", Table.parse(COLUMNS + rows, "figures"), SENT);
    }

    @Test
    void figuresWorkedFromWhatWeSentPassWhateverTheVat() {
        Vat.Checked c = check("york,600.00,50.00,1.23,4.56,-3.33\nleeds,120.00,0.00,99.00,0.00,99.00\n");
        assertThat(c.problem()).isNull();
        assertThat(c.quality().failed()).isEmpty();
    }

    @Test
    void eachThingWrongIsNamed() {
        assertThat(check("york,600.00,55.00,1.00,0.00,1.00\nleeds,120.00,0.00,2.00,1.00,3.00\n")).satisfies(c -> {
            assertThat(c.problem()).isEqualTo("york, the purchases are £55.00 where we sent £50.00; "
                    + "leeds, £2.00 less £1.00 isn't £3.00");
            assertThat(c.quality().failed()).extracting(Quality.Fact::condition).containsExactly("as-sent", "adds-up");
        });
        assertThat(check("york,600.00,50.00,1.00,0.00,1.00\n").problem()).isEqualTo("leeds: there is no line for it");
        assertThat(check("york,600.00,50.00,1.00,0.00,1.00\nyork,600.00,50.00,1.00,0.00,1.00\nleeds,120.00,0.00,1.00,0.00,1.00\n")
                .problem()).isEqualTo("york: it is there twice");
        assertThat(check("york,600.00,50.00,1.00\nleeds,120,0.00,1.00,0.00,1.00\nbath,1.00,1.00,1.00,1.00,0.00\n").problem())
                .contains("york: a figure is missing", "leeds: a figure is missing", "bath: we sent nothing for it");
        assertThat(Vat.check("figures", Table.parse("shop,vat\nyork,1.00\n", "figures"), SENT).problem()).startsWith("the columns");
    }
}
