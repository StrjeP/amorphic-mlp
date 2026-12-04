package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Candidate;
import dev.amorphic.addressing.Preference;
import dev.amorphic.addressing.Resolution;
import dev.amorphic.addressing.Resolver;
import dev.amorphic.composer.Recipe;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The catalogue's answer to a {@link Lookup} (spec 05, section 10).
 *
 * @param catalogue the catalogue that answered
 * @param version   its version when it answered
 * @param entries   every entry the request matches that the asker may have for the use asked, in the catalogue's own
 *                  shape (withdrawn and planned included)
 * @param tree      the same entries as served, or null for an answer worked out in memory without one
 * @param chosen    the entry the catalogue resolves the request to, or null (always null for tooling)
 * @param noMatch   why nothing could be chosen, or null
 */
public record Answer(Address catalogue, String version, Lookup asked, Catalogue entries, JsonNode tree,
        Address chosen, List<String> warnings, String noMatch) {

    public Answer {
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }

    /** {@code lookup} answered from the whole catalogue {@code whole} (and its tree, if it has one). */
    public static Answer of(Address catalogue, String version, Catalogue whole, JsonNode wholeTree, Lookup lookup) {
        Address request = lookup.address();
        ObjectNode tree = wholeTree == null ? null : JsonNodeFactory.instance.objectNode();
        ObjectNode capsTree = tree == null ? null : tree.putObject("capabilities");
        Map<String, Catalogue.Capability> caps = new LinkedHashMap<>();
        List<Candidate> matched = new ArrayList<>();

        whole.capabilities().forEach((name, c) -> {
            List<Catalogue.Version> versions = c.versions() == null ? List.of() : c.versions();
            JsonNode versionsTree = wholeTree == null ? null : wholeTree.path("capabilities").path(name).path("versions");
            List<Catalogue.Version> kept = new ArrayList<>();
            ArrayNode keptTree = JsonNodeFactory.instance.arrayNode();
            for (int i = 0; i < versions.size(); i++) {
                Catalogue.Version v = versions.get(i);
                if (request.matches(v.address())) {
                    matched.add(v);
                    if (sees(lookup, v)) {
                        kept.add(v);
                        if (versionsTree != null) {
                            keptTree.add(versionsTree.get(i).deepCopy());
                        }
                    }
                }
            }
            if (!kept.isEmpty()) {
                caps.put(name, new Catalogue.Capability(c.kind(), c.description(), kept));
                if (capsTree != null) {
                    ObjectNode cap = ((ObjectNode) wholeTree.path("capabilities").path(name)).deepCopy();
                    cap.set("versions", keptTree);
                    capsTree.set(name, cap);
                }
            }
        });
        List<Recipe> outcomes = pick(request, lookup, whole.outcomes(), wholeTree, "outcomes", tree, matched);
        List<Catalogue.Schema> schemas = pick(request, lookup, whole.schemas(), wholeTree, "schemas", tree, matched);

        Address chosen = null;
        List<String> warnings = List.of();
        String noMatch = null;
        if (!lookup.tooling()) {
            Resolution<Candidate> r = Resolver.resolve(request, matched, Preference.HIGHEST_VERSION, lookup.caller(),
                    lookup.use());
            if (r instanceof Resolution.Resolved<Candidate> ok) {
                chosen = ok.candidate().address();
                warnings = ok.warnings();
            } else {
                noMatch = ((Resolution.NoMatch<Candidate>) r).reason();
            }
        }
        return new Answer(catalogue, version, lookup, new Catalogue(caps, outcomes, schemas, null), tree, chosen,
                warnings, noMatch);
    }

    private static boolean sees(Lookup lookup, Candidate c) {
        return lookup.tooling() || c.visibility().allows(lookup.caller(), lookup.use());
    }

    private static <C extends Candidate> List<C> pick(Address request, Lookup lookup, List<C> all, JsonNode wholeTree,
            String section, ObjectNode tree, List<Candidate> matched) {
        List<C> kept = new ArrayList<>();
        ArrayNode keptTree = tree == null ? null : tree.putArray(section);
        Iterator<JsonNode> nodes = wholeTree == null ? null : wholeTree.path(section).iterator();
        for (C c : all) {
            JsonNode node = nodes == null ? null : nodes.next();
            if (request.matches(c.address())) {
                matched.add(c);
                if (sees(lookup, c)) {
                    kept.add(c);
                    if (keptTree != null) {
                        keptTree.add(node.deepCopy());
                    }
                }
            }
        }
        return kept;
    }

    /** The chosen entry, of kind {@code C} from {@code among}, or why there is none. */
    public <C extends Candidate> Resolution<C> resolution(List<C> among) {
        if (chosen == null) {
            return new Resolution.NoMatch<>(asked.address(), noMatch == null
                    ? "the catalogue chose nothing for " + asked : noMatch);
        }
        return among.stream().filter(c -> c.address().equals(chosen)).findFirst()
                .<Resolution<C>>map(c -> new Resolution.Resolved<>(c, warnings))
                .orElseGet(() -> new Resolution.NoMatch<>(asked.address(), "the catalogue chose " + chosen
                        + ", which isn't among its entries for " + asked));
    }

    /** The chosen recipe, or why there is none. */
    public Resolution<Recipe> recipe() {
        return resolution(entries.outcomes());
    }

    /** The chosen schema, or why there is none. */
    public Resolution<Catalogue.Schema> schema() {
        return resolution(entries.schemas());
    }

    /** The capability version at exactly {@code address}, among the entries. */
    public Optional<Catalogue.Version> version(Address address) {
        return entries.find(address.name(), address);
    }
}
