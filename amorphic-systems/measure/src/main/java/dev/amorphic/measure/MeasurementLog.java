package dev.amorphic.measure;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/** Every measurement, appended and never changed: one JSON line each, read back on start. */
public final class MeasurementLog {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path file;
    private final List<Measurement> held = new ArrayList<>();

    /** @param file where the lines are appended, or null to keep them in memory only */
    public MeasurementLog(Path file) {
        this.file = file;
        if (file != null && Files.exists(file)) {
            try {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (!line.isBlank()) {
                        held.add(Measurement.read(JSON.readTree(line)));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't read the measurements back from " + file, e);
            }
        }
    }

    /** Records {@code measurement}; one thing's measurements of one measure are made in day order, one a day. */
    public synchronized void append(Measurement measurement) {
        List<Measurement> before = of(measurement.of(), measurement.measure());
        if (!before.isEmpty() && !measurement.on().isAfter(before.get(before.size() - 1).on())) {
            throw new IllegalArgumentException("the " + measurement.measure() + " of " + measurement.of()
                    + " was last measured on " + before.get(before.size() - 1).on() + "; got " + measurement.on());
        }
        if (file != null) {
            try {
                Files.createDirectories(file.toAbsolutePath().getParent());
                Files.writeString(file, JSON.writeValueAsString(measurement.json()) + "\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException("can't record the measurement in " + file, e);
            }
        }
        held.add(measurement);
    }

    /** Every measurement of {@code measure} of {@code of}, oldest first. */
    public synchronized List<Measurement> of(Address of, String measure) {
        return held.stream().filter(m -> m.of().equals(of) && m.measure().equals(measure)).toList();
    }
}
