package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

/** Orders are read back from the decisions, so one written with the names used before must still be read. */
class OlderOrderTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void anOrderWrittenWithTheEarlierNamesIsReadAsItWas() throws Exception {
        Orders.Order o = Orders.order(JSON.readTree("""
                {"id": "BK-017-2", "item": "BK-017", "promised": "2027-02-12", "promise": "BK-017-2027-02-11", "copies": 80}
                """));

        assertThat(o.needed()).isEqualTo("2027-02-12");
        assertThat(o.serves()).isEqualTo("BK-017-2027-02-11");
        assertThat(Orders.order(JSON.valueToTree(o))).as("written again, with today's names").isEqualTo(o);
    }

    @Test
    void oneThatDoesNotSayWhatItServesServesTheDayItIsNeededBy() throws Exception {
        assertThat(Orders.order(JSON.readTree("""
                {"id": "BK-017-1", "item": "BK-017", "promised": "2027-02-12"}
                """)).serves()).isEqualTo("BK-017-2027-02-12");
    }
}
