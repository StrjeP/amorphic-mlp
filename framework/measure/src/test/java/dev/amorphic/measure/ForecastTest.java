package dev.amorphic.measure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A water butt in a garden, filling with rain: it holds 200 litres. */
class ForecastTest {

    private static final Address BUTT = Address.parse("pkg:garden/water-butt");
    private static final LocalDate FIRST = LocalDate.of(2026, 3, 1);

    private static List<Measurement> litres(long... amounts) {
        List<Measurement> out = new ArrayList<>();
        for (int i = 0; i < amounts.length; i++) {
            out.add(new Measurement(BUTT, "litres", FIRST.plusDays(i), amounts[i]));
        }
        return out;
    }

    @Test
    void aSteadyRiseNamesTheFirstDayItWouldOverflow() {
        Forecast f = Forecast.of(litres(100, 110, 120, 130), 14, 3).orElseThrow();

        assertThat(f.perDay()).isEqualTo(10);
        assertThat(f.on(LocalDate.of(2026, 3, 11))).isEqualTo(200); // exactly full, and nothing spilt
        assertThat(f.passes(200)).contains(LocalDate.of(2026, 3, 12));
    }

    @Test
    void anUnevenRiseIsEvenedOut() {
        Forecast f = Forecast.of(litres(100, 108, 122, 128, 140), 14, 3).orElseThrow();

        assertThat(f.perDay()).isEqualTo(10);
        assertThat(f.passes(200)).contains(LocalDate.of(2026, 3, 12));
    }

    @Test
    void tooFewMeasurementsSayNothing() {
        assertThat(Forecast.of(litres(100, 110), 14, 3)).isEmpty();
    }

    @Test
    void whatIsFallingOrStillNeverOverflows() {
        assertThat(Forecast.of(litres(130, 120, 110), 14, 3).orElseThrow().passes(200)).isEmpty();
        assertThat(Forecast.of(litres(130, 130, 130), 14, 3).orElseThrow().passes(200)).isEmpty();
    }

    @Test
    void onlyTheLatestCountSoASuddenJumpIsCaughtUpWith() {
        long[] rain = new long[20];
        for (int i = 0; i < rain.length; i++) {
            rain[i] = i < 10 ? i : 10 + (i - 10) * 5L; // a litre a day, then five
        }

        Forecast early = Forecast.of(litres(java.util.Arrays.copyOf(rain, 12)), 7, 3).orElseThrow();
        Forecast late = Forecast.of(litres(rain), 7, 3).orElseThrow();

        assertThat(early.perDay()).isBetween(1.0, 5.0);
        assertThat(late.perDay()).isEqualTo(5);
        assertThat(late.over()).isEqualTo(7);
    }

    @Test
    void theSameRiseCanBeDrawnOnFromElsewhere() {
        Forecast f = Forecast.of(litres(100, 110, 120), 14, 3).orElseThrow()
                .startingAt(new Measurement(BUTT, "litres", LocalDate.of(2026, 4, 1), 0)); // emptied

        assertThat(f.passes(200)).contains(LocalDate.of(2026, 4, 22));
    }

    @Test
    void alreadyOverIsTheNextDay() {
        assertThat(Forecast.of(litres(190, 200, 210), 14, 3).orElseThrow().passes(200))
                .contains(LocalDate.of(2026, 3, 4));
    }

    @Test
    void theLogKeepsEachThingsMeasurementsInDayOrderAndReadsThemBack(@TempDir Path folder) {
        MeasurementLog log = new MeasurementLog(folder.resolve("measurements.jsonl"));
        litres(100, 110).forEach(log::append);
        log.append(new Measurement(BUTT, "degrees", FIRST, 8));

        assertThatThrownBy(() -> log.append(new Measurement(BUTT, "litres", FIRST, 90)))
                .hasMessageContaining("last measured on 2026-03-02");
        assertThat(new MeasurementLog(folder.resolve("measurements.jsonl")).of(BUTT, "litres"))
                .isEqualTo(litres(100, 110));
    }
}
