package dev.amorphic.delivery;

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
import java.util.Optional;

/**
 * Every delivery, appended and never changed: one JSON line each, read back on start, like the topology log. What a
 * location's name shows in an environment is its latest delivery there. A name moves only by a decision that changes
 * which recipe delivers where, recorded here as a delivery of a dataset already made: nothing is rebuilt. When a
 * dataset's bytes go, its line stays, with its id, hash and quality facts.
 */
public final class DeliveryLog {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path file;
    private final List<Delivery> held = new ArrayList<>();

    /** @param file where the lines are appended, or null to keep them in memory only */
    public DeliveryLog(Path file) {
        this.file = file;
        if (file != null && Files.exists(file)) {
            try {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (!line.isBlank()) {
                        held.add(Delivery.read(JSON.readTree(line)));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't read the deliveries back from " + file, e);
            }
        }
    }

    public static DeliveryLog inMemory() {
        return new DeliveryLog(null);
    }

    /** Records {@code delivery}. */
    public synchronized void append(Delivery delivery) {
        if (file != null) {
            try {
                Files.createDirectories(file.toAbsolutePath().getParent());
                Files.writeString(file, JSON.writeValueAsString(delivery.json()) + "\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException("can't record the delivery in " + file, e);
            }
        }
        held.add(delivery);
    }

    /** Every delivery, oldest first. */
    public synchronized List<Delivery> deliveries() {
        return List.copyOf(held);
    }

    /**
     * What {@code location}'s name shows in {@code environment}: the latest delivery there of the newest cycle it has,
     * the one first delivered to the location (in any environment) most recently. Rebuilding or correcting an earlier
     * cycle, a delivery of that cycle made later, changes what {@link #of} says for it, not what the name shows now.
     */
    public synchronized Optional<Delivery> shows(Address location, String environment) {
        java.util.Map<String, Integer> first = new java.util.HashMap<>();
        java.util.Set<String> here = new java.util.HashSet<>();
        for (int i = 0; i < held.size(); i++) {
            Delivery d = held.get(i);
            if (d.location().equals(location)) {
                first.putIfAbsent(d.cycle(), i);
                if (d.environment().equals(environment)) {
                    here.add(d.cycle());
                }
            }
        }
        return here.stream().max(java.util.Comparator.comparing(first::get))
                .flatMap(newest -> of(location, environment, newest));
    }

    /** The latest delivery to {@code location} in {@code environment} for {@code cycle}, if any. */
    public synchronized Optional<Delivery> of(Address location, String environment, String cycle) {
        for (int i = held.size() - 1; i >= 0; i--) {
            Delivery d = held.get(i);
            if (d.location().equals(location) && d.environment().equals(environment) && d.cycle().equals(cycle)) {
                return Optional.of(d);
            }
        }
        return Optional.empty();
    }

    /**
     * How many datasets named {@code name} have been delivered for {@code cycle}, anywhere, each counted once however
     * many names have shown it: the next takes the next id.
     */
    public synchronized int count(String name, String cycle) {
        return (int) held.stream().map(d -> d.dataset().id()).filter(id -> id.name().equals(name)
                && id.qualifier("id").orElse("").startsWith(cycle + ".")).distinct().count();
    }
}
