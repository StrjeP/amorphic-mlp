package dev.amorphic.docker;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MeasuredTest {

    @Test
    void memoryIsReadInBytes() {
        assertThat(Measured.bytes("34.27MiB / 256MiB")).isEqualTo(35934700.0);
        assertThat(Measured.bytes("0B / 0B")).isEqualTo(0.0);
        assertThat(Measured.bytes("1.5GiB / 4GiB")).isEqualTo(1610612736.0);
        assertThat(Measured.bytes("2kB / 4GB")).isEqualTo(2000.0);
        assertThat(Measured.bytes("-- / --")).isNull();
        assertThat(Measured.bytes("1.2.3MiB")).isNull();
        assertThat(Measured.bytes(null)).isNull();
    }

    @Test
    void aShareIsInProcessors() {
        assertThat(Measured.share("150.00%")).isEqualTo(1.5);
        assertThat(Measured.share("--")).isNull();
        assertThat(Measured.share(null)).isNull();
    }

    @Test
    void theSmallestLimitIsWhatCounts() {
        assertThat(Measured.processors(5e8, 0.0, 0.0, null)).isEqualTo(0.5);
        assertThat(Measured.processors(0.0, 150_000.0, 0.0, null)).isEqualTo(1.5);
        assertThat(Measured.processors(0.0, 50_000.0, 200_000.0, null)).isEqualTo(0.25);
        assertThat(Measured.processors(0.0, 0.0, 0.0, "0-2,5")).isEqualTo(4.0);
        assertThat(Measured.processors(3e9, 0.0, 0.0, "1")).isEqualTo(1.0);
        assertThat(Measured.processors(0.0, -1.0, 0.0, null)).isEqualTo(0.0);
        assertThat(Measured.processors(3e9, 0.0, 0.0, "a few")).isNull();
        assertThat(Measured.processors(null, null, null, null)).isNull();
    }
}
