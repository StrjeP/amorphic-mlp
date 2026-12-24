package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * How several parts are brought together to make something that stays, such as a service (spec 10, sections 4 and 6). A
 * recipe of steps gives a result and is over ({@link dev.amorphic.composer.Recipe}); this is the other kind. It is only a
 * page in a book: what runs is an instance made from it.
 *
 * @param owner    who answers for it
 * @param parts    what it brings together, by the name each part has here
 * @param room     what it takes, besides whatever fills the parts left open
 * @param template how long to wait for one to start (spec 07, section 5), or null if it doesn't say
 * @param front    which part goes in front of another, or null if none does
 */
public record RecipeOfParts(Address address, String description, String owner, Map<String, Part> parts, Room room,
        Address template, Front front) {

    /**
     * One part in front of another, so that the work can be asked for in a different way (spec 09, section 5).
     *
     * @param part  the one in front, by its name here
     * @param work  the one that does the work, which is left open
     * @param asked how the two together are asked across the network: {@code rest} or {@code envelope}
     */
    public record Front(String part, String work, String asked) {}

    /** One part: {@code is} says exactly which version it is, or else it is left open, and {@code any} says what may fill it. */
    public record Part(Address is, Map<String, String> any) {

        public Part {
            if ((is == null) == (any == null)) {
                throw new IllegalArgumentException("a part is either named or left open");
            }
            any = any == null ? null : Collections.unmodifiableMap(new TreeMap<>(any));
        }

        public boolean open() {
            return is == null;
        }

        /** What may fill it: {@code any module with lang=java}. */
        String wanted() {
            return "any module" + (any.isEmpty() ? "" : " with " + any.entrySet().stream()
                    .map(q -> q.getKey() + "=" + q.getValue()).collect(Collectors.joining(" and ")));
        }
    }

    public RecipeOfParts {
        parts = Collections.unmodifiableMap(new LinkedHashMap<>(parts));
    }

    /** The names of the parts left open; none if it can be followed as it is. */
    public List<String> open() {
        return parts.entrySet().stream().filter(p -> p.getValue().open()).map(Map.Entry::getKey).toList();
    }
}
