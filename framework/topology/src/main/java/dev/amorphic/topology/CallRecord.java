package dev.amorphic.topology;

import dev.amorphic.addressing.Address;
import java.time.Instant;
import java.util.List;

/**
 * One call (spec 03, section 4): its request envelope's id, what caused it, the routing generation in force, the
 * topology it ran on, and when. This is how causation links to the topology: the record names the envelope.
 * {@code plan} is the plan it ran from, when its recipe was made from one (null otherwise): the plan is what was
 * intended, the topology what happened.
 */
public record CallRecord(String envelope, List<String> causedBy, long generation, Address topology, Instant at,
        Address plan) {

    public CallRecord(String envelope, List<String> causedBy, long generation, Address topology, Instant at) {
        this(envelope, causedBy, generation, topology, at, null);
    }

    public CallRecord {
        causedBy = causedBy == null ? List.of() : List.copyOf(causedBy);
    }
}
