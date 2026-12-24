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
 * @param group   the many that this is one of, for which a lens is agreed once; null if it is only itself
 */
public record Item(Address address, String speaker, Map<String, Recorded> aspects, Group group) {

    /**
     * Many items that one person speaks for, and that come and go, such as everything that runs on one computer. A lens is
     * agreed for all of them at once, whichever there are on the day (spec 08, section 8).
     *
     * @param address what they are called together, such as {@code pkg:kitchen.order/*?table=4}
     */
    public record Group(Address address, String speaker) {
        public Group {
            Objects.requireNonNull(address, "a group needs an address");
            if (speaker == null || speaker.isBlank()) {
                throw new IllegalArgumentException(address + " needs somebody to speak for it");
            }
        }

        @Override
        public String toString() {
            return address.toString();
        }
    }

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
        if (group != null && !group.speaker().equals(speaker)) {
            throw new IllegalArgumentException(speaker + " speaks for " + address + ", and " + group.speaker() + " for "
                    + group + ", so it can't be agreed with the rest");
        }
    }

    public Item(Address address, String speaker, Map<String, Recorded> aspects) {
        this(address, speaker, aspects, null);
    }

    /** One of {@code group}, whose speaker speaks for this too. */
    public Item(Address address, Map<String, Recorded> aspects, Group group) {
        this(address, group.speaker(), aspects, group);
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
