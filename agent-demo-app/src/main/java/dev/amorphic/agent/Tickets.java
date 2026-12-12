package dev.amorphic.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The eval set, {@code tickets/eval.yaml}: tickets with their right answers, in slices, in the file's order. */
public final class Tickets {

    private record EvalSet(List<Ticket> tickets) {}

    private final Map<String, Ticket> tickets = new LinkedHashMap<>();

    public Tickets(Path file) {
        try {
            for (Ticket t : new ObjectMapper(new YAMLFactory()).readValue(file.toFile(), EvalSet.class).tickets()) {
                if (tickets.put(t.id(), t) != null) {
                    throw new IllegalArgumentException(file + " has " + t.id() + " twice");
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the eval set " + file, e);
        }
    }

    public List<Ticket> all() {
        return List.copyOf(tickets.values());
    }

    public Optional<Ticket> ticket(String id) {
        return Optional.ofNullable(tickets.get(id));
    }
}
