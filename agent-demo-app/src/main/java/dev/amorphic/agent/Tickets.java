package dev.amorphic.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A file of tickets, in its order: the eval set, {@code tickets/eval.yaml}, with right answers and slices, or the live ones,
 * {@code tickets/live.yaml}, with neither.
 */
public final class Tickets {

    private record EvalSet(String address, List<Ticket> tickets) {}

    private final Map<String, Ticket> tickets = new LinkedHashMap<>();
    private final Address address;

    public Tickets(Path file) {
        try {
            byte[] bytes = Files.readAllBytes(file);
            EvalSet set = new ObjectMapper(new YAMLFactory()).readValue(bytes, EvalSet.class);
            this.address = Address.parse(set.address()).with("hash", hash(bytes));
            for (Ticket t : set.tickets()) {
                if (tickets.put(t.id(), t) != null) {
                    throw new IllegalArgumentException(file + " has " + t.id() + " twice");
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the tickets " + file, e);
        }
    }

    /** Which version of the set this is, with a hash of it: an edit that forgot to change the version still shows. */
    public Address address() {
        return address;
    }

    static String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).substring(0, 12);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public List<Ticket> all() {
        return List.copyOf(tickets.values());
    }

    public Optional<Ticket> ticket(String id) {
        return Optional.ofNullable(tickets.get(id));
    }
}
