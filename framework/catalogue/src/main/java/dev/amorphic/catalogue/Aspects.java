package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The names of the root's aspects, and the one part of the catalogue's definition that stays in code: how an address says
 * what kind of entry it is (spec 05, section 24). Which aspects each kind may have, and their schemas, are in the
 * catalogue itself ({@link Definition}).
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
    /** A definition's one aspect: the aspects of its kind. */
    public static final String ASPECTS = "aspects";
    /** A catalogue entry's link: which addresses that catalogue also holds, and who may be referred there. */
    public static final String LINK = "link";
    /** On an outcome the planner made: the plan it came from (spec 05, section 38). */
    public static final String PLAN = "plan";
    /**
     * What one step of a version costs, as named measures ({@code { passes: 1, copies: 1 }}). The root's definitions
     * don't name it: a catalogue that wants costs adds a schema and a later version definition that names it (spec 05,
     * pass 4), and readers take it from any version that has one.
     */
    public static final String COST = "cost";
    /**
     * How a version can run inside one pass with others ({@code { over: orders, as: row-by-row, cost: {...} }}). Like
     * {@link #COST}, the root's definitions don't name it: a catalogue that wants fusion adds a schema and a version definition.
     */
    public static final String FUSION = "fusion";

    /** On a template: how long starting may take, and what to do then (spec 07, section 5). */
    public static final String STARTING = "starting";
    /** On a template: the same, for coming back once lost. */
    public static final String COMING_BACK = "coming-back";
    /**
     * The template a version uses instead of the one for where it runs. Like {@link #COST}, the root's definitions don't
     * name it: a catalogue that wants it adds a version definition.
     */
    public static final String TEMPLATE = "template";
    /**
     * Ways to call a version besides its {@link #ACCESS} ({@code { ways: [ { via: adapter, adapter: {...} } ] }}). Like
     * {@link #COST}, the root's definitions don't name it: a catalogue that wants it adds a version definition.
     */
    public static final String OTHER_WAYS = "other-ways";

    /** On the definition of a kind of place: what it is, and how the address of one is read ({@link PlaceKind}). */
    public static final String PLACE = "place";
    /** On a place: what it is inside, besides the places its address names (spec 10, section 8). */
    public static final String INSIDE = "inside";

    /** On a recipe of parts: its parts, some of them left open, and the room it takes (spec 05, section 51). */
    public static final String NEEDS = "needs";
    /** On a recipe of parts: which other one it fills, and with what. A recipe has this or {@link #NEEDS}. */
    public static final String FILLS = "fills";
    /** Which part of a recipe of parts goes in front of another, and how the two together are asked. */
    public static final String FRONT = "front";
    /**
     * How a version can be picked up and used in other programs. Like {@link #COST}, the root's definitions don't name it: a
     * catalogue that wants it adds a version definition.
     */
    public static final String MODULE = "module";
    /**
     * What a version has to do, in words. An entry with this is the specification of that version, and not something that
     * runs ({@link Kind#SPEC}).
     */
    public static final String SPEC = "spec";
    /** On a {@link Kind#SPEC}: the test cases that show whether a build meets it, with the right answers (spec 05, section 54). */
    public static final String CASES = "cases";
    /** Who answers for a version ({@code { name: larder-team }}). It has no schema in the root: catalogues have their own. */
    public static final String OWNER = "owner";

    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9-]*");

    /** What kind of entry an address is. */
    public enum Kind {
        /** A name with no version: {@code pkg:amorphic/pricing-calc}. */
        CAPABILITY,
        /** A capability's version, with qualifiers: {@code pkg:amorphic/pricing-calc@1.1?lang=java}. */
        VERSION,
        /**
         * What a version has to do, whoever builds it: {@code pkg:amorphic/pricing-calc@1.1}, with the aspect
         * {@link Aspects#SPEC}. It is never run, so nothing asked for ever resolves to it.
         */
        SPEC,
        /** {@code pkg:outcome/<name>@<version>}. */
        OUTCOME,
        /** {@code pkg:schema/<name>@<version>}. */
        SCHEMA,
        /** {@code pkg:definition/<kind>@<version>}: which aspects a kind of entry may have. */
        DEFINITION,
        /** {@code pkg:catalogue/<name>}: another catalogue, and what it holds (pass 5). */
        CATALOGUE,
        /** {@code pkg:location/<name>}: where an outcome's result lands, with its environments. */
        LOCATION,
        /** {@code pkg:dataset/<name>}: a kind of data, with its owner and how long it is kept; its items carry an id. */
        DATASET,
        /** {@code pkg:template/<name>}: how long things of one technology may take to start and to come back. */
        TEMPLATE,
        /** {@code pkg:place.<kind>/<name>?...}: somewhere that things run or are kept ({@link PlaceKind}). */
        PLACE,
        /** {@code pkg:recipe/<name>@<version>}: a recipe of parts, for something that stays ({@link RecipeOfParts}). */
        RECIPE;

        public String label() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** The kind whose label is {@code label}, or null. */
        public static Kind labelled(String label) {
            for (Kind s : values()) {
                if (s.label().equals(label)) {
                    return s;
                }
            }
            return null;
        }

        /** The kind of an entry at {@code address} with these aspects: what the address names, or a {@link #SPEC}. */
        static Kind of(Address address, Set<String> aspects) {
            Kind kind = of(address);
            return kind == VERSION && aspects.contains(Aspects.SPEC) ? SPEC : kind;
        }

        /**
         * The kind of entry {@code address} names; an address that can't be an entry (a range) fails. A specification's
         * address is a version's, so only its {@link Entry} can tell the two apart.
         */
        public static Kind of(Address address) {
            String kind = address.kind();
            if (dev.amorphic.addressing.Instance.KIND.equals(kind)) {
                throw new IllegalArgumentException(address + " names a running instance, which the inventory finds;"
                        + " a catalogue holds what it realises");
            }
            if (kind.equals("place") || kind.startsWith("place.")) {
                if (kind.equals("place")) {
                    throw new IllegalArgumentException(address + " doesn't say what kind of place it is, such as"
                            + " pkg:place.region/" + address.name());
                }
                if (address.version().isPresent() || address.range().isPresent()) {
                    throw new IllegalArgumentException("a place has no version; got " + address);
                }
                return PLACE;
            }
            if ("catalogue".equals(kind) || "location".equals(kind) || "dataset".equals(kind)
                    || "template".equals(kind)) {
                if (address.version().isPresent() || address.range().isPresent() || !address.qualifiers().isEmpty()) {
                    throw new IllegalArgumentException("a " + kind + " entry is a name: pkg:" + kind + "/<name>; got "
                            + address);
                }
                return switch (kind) {
                    case "catalogue" -> CATALOGUE;
                    case "location" -> LOCATION;
                    case "dataset" -> DATASET;
                    default -> TEMPLATE;
                };
            }
            if ("outcome".equals(kind) || "schema".equals(kind) || "definition".equals(kind) || "recipe".equals(kind)) {
                if (address.version().isEmpty() || !address.qualifiers().isEmpty()) {
                    throw new IllegalArgumentException("a " + kind + " entry is at an exact version: pkg:" + kind
                            + "/<name>@<version>; got " + address);
                }
                return switch (kind) {
                    case "outcome" -> OUTCOME;
                    case "schema" -> SCHEMA;
                    case "recipe" -> RECIPE;
                    default -> DEFINITION;
                };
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

    private Aspects() {}

    /** {@code names} checked as aspect names: lower case words joined by hyphens. */
    public static Set<String> check(Set<String> names) {
        for (String n : names) {
            if (n == null || !NAME.matcher(n).matches()) {
                throw new IllegalArgumentException("'" + n + "' is not an aspect name (lower case words joined by"
                        + " hyphens)");
            }
        }
        return Set.copyOf(names);
    }
}
