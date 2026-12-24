package dev.amorphic.lens;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Something with an address, and everything recorded about it. It is only ever seen through a lens, so this never
 * leaves the program that holds it.
 *
 * @param speaker who speaks for it, and so has to agree to a lens over it: for a person, themselves or somebody trusted
 *                to act for them
 * @param aspects what is recorded, by the aspect's name
 */
public record Item(Address address, String speaker, Map<String, Recorded> aspects) {

    /** The aspect that says who is what to this item: a list of {@code {who, is}}. */
    public static final String RELATIONSHIPS = "relationships";

    /** One aspect, and when it was recorded. */
    public record Recorded(Aspect aspect, Instant at) {
        public Recorded {
            Objects.requireNonNull(aspect, "nothing is recorded without an aspect");
            Objects.requireNonNull(at, "an aspect says when it was recorded");
        }
    }

    public Item {
        Objects.requireNonNull(address, "an item needs an address");
        if (speaker == null || speaker.isBlank()) {
            throw new IllegalArgumentException(address + " needs somebody to speak for it");
        }
        aspects = Collections.unmodifiableMap(new LinkedHashMap<>(aspects));
    }

    /** What is recorded at {@code path}, or a missing node if nothing is. */
    JsonNode at(Path path) {
        Recorded recorded = aspects.get(path.aspect());
        JsonNode node = recorded == null ? MissingNode.getInstance() : recorded.aspect().body();
        for (String name : path.within()) {
            node = node.path(name);
        }
        return node.isNull() ? MissingNode.getInstance() : node;
    }

    /** What {@code viewer} is to this item. Anything written there that can't be read counts for nothing. */
    Set<String> relationshipsOf(String viewer) {
        Set<String> found = new LinkedHashSet<>();
        for (JsonNode one : at(new Path(RELATIONSHIPS))) {
            if (one.path("who").isTextual() && one.path("who").asText().equals(viewer) && one.path("is").isTextual()) {
                found.add(one.path("is").asText());
            }
        }
        return found;
    }

    /** Not what is recorded, so that a log line about an item gives nothing away. */
    @Override
    public String toString() {
        return address.toString();
    }
}
