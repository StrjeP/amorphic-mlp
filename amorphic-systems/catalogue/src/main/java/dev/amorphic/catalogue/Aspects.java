package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The catalogue's model (spec 05, section 16): which aspects each sort of entry may have, and each aspect's schema. Built
 * in for now; storing it in the catalogue itself is the next step.
 */
public final class Aspects {

    public static final String ABOUT = "about";
    public static final String PLACEMENT = "placement";
    public static final String ACCESS = "access";
    public static final String CONTRACT = "contract";
    public static final String VISIBILITY = "visibility";
    public static final String LIFECYCLE = "lifecycle";
    public static final String RECIPE = "recipe";
    public static final String CONTENT = "content";

    /** What sort of entry an address is. */
    public enum Sort {
        /** A name with no version: {@code pkg:amorphic/pricing-calc}. */
        CAPABILITY(List.of(ABOUT)),
        /** A capability's version, with qualifiers: {@code pkg:amorphic/pricing-calc@2.1?lang=java}. */
        VERSION(List.of(PLACEMENT, ACCESS, CONTRACT, VISIBILITY, LIFECYCLE)),
        /** {@code pkg:outcome/<name>@<version>}. */
        OUTCOME(List.of(ABOUT, RECIPE, VISIBILITY)),
        /** {@code pkg:schema/<name>@<version>}. */
        SCHEMA(List.of(CONTENT));

        private final List<String> aspects;

        Sort(List<String> aspects) {
            this.aspects = aspects;
        }

        public List<String> aspects() {
            return aspects;
        }

        public String label() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** The sort of entry {@code address} names; an address that can't be an entry (a range) fails. */
        public static Sort of(Address address) {
            if ("outcome".equals(address.kind()) || "schema".equals(address.kind())) {
                if (address.version().isEmpty()) {
                    throw new IllegalArgumentException("an " + address.kind() + " entry is at an exact version: "
                            + "pkg:" + address.kind() + "/<name>@<version>; got " + address);
                }
                return "outcome".equals(address.kind()) ? OUTCOME : SCHEMA;
            }
            if (address.version().isPresent()) {
                return VERSION;
            }
            if (address.range().isPresent() || !address.qualifiers().isEmpty()) {
                throw new IllegalArgumentException("an entry is a capability (a name, no version) or a version; "
                        + address + " is neither");
            }
            return CAPABILITY;
        }
    }

    /** The fields each aspect's body may have, for the aspects whose body is flat. */
    static final Map<String, Set<String>> FIELDS = Map.of(
            ABOUT, Set.of("kind", "description"),
            PLACEMENT, Set.of("locations", "service"),
            LIFECYCLE, Set.of("withdrawn", "planned"),
            RECIPE, Set.of("input", "steps"),
            CONTENT, Set.of("file", "content"));

    /** Aspects fixed once given: part of what their version is (spec 05, section 17). */
    static final Set<String> FIXED = Set.of(CONTRACT, CONTENT);

    private Aspects() {}

    /** Every aspect the model knows. */
    public static Set<String> names() {
        Set<String> all = new LinkedHashSet<>();
        for (Sort s : Sort.values()) {
            all.addAll(s.aspects());
        }
        return all;
    }

    /** The schema of the aspect {@code name}: {@code pkg:schema/catalogue-<name>@1.0}. */
    public static Address schema(String name) {
        if (!names().contains(name)) {
            throw new IllegalArgumentException("aspect '" + name + "' is not in the catalogue's model (known: "
                    + String.join(", ", names()) + ")");
        }
        return Address.parse("pkg:schema/catalogue-" + name + "@1.0");
    }

    /** {@code names} checked against the model. */
    public static Set<String> check(Set<String> names) {
        names.forEach(Aspects::schema);
        return Set.copyOf(names);
    }
}
