package dev.amorphic.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Where a bakery keeps its papers: the shelf in the shop, or the attic. */
class StorageTest {

    @Test
    void theAtticSaysWhatItHoldsHowLongItTakesAndWhatItCosts() throws Exception {
        Storage attic = Storage.read(new ObjectMapper().readTree("""
                {"size": 5000000, "delay": "PT1.5S", "price": {"amount": 0.02, "currency": "GBP"}}"""));

        assertThat(attic.size()).isEqualTo(5_000_000);
        assertThat(attic.delay()).isEqualTo(Duration.ofMillis(1500));
        assertThat(attic.monthly(2_500_000)).isEqualByComparingTo("0.05");
        assertThat(attic.currency()).isEqualTo("GBP");
    }
}
