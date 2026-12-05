package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Candidate;
import dev.amorphic.addressing.Preference;
import dev.amorphic.addressing.Resolution;
import dev.amorphic.addressing.Resolver;
import dev.amorphic.composer.Recipe;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The catalogue's answer to a {@link Lookup} (spec 05, sections 10 and 18).
 *
 * @param catalogue the catalogue that answered
 * @param version   its version when it answered
 * @param entries   every entry the request matches that the asker may have for the use asked (withdrawn and planned
 *                  included), each with only the aspects asked for, read as a typed catalogue
 * @param wire      the same entries, with each version's capability entry; null for an answer worked out in memory
 * @param chosen    the entry the catalogue resolves the request to, or null (always null for tooling)
 * @param noMatch   why nothing could be chosen, or null
 */
public record Answer(Address catalogue, String version, Lookup asked, Catalogue entries, List<Entry> wire,
        Address chosen, List<String> warnings, String noMatch) {

    public Answer {
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
        wire = wire == null ? null : List.copyOf(wire);
    }

    /**
     * {@code lookup} answered from the whole catalogue: {@code whole} typed, and {@code all} its entries by address (or
     * null, for a catalogue held only typed). What matches, what the asker may see and what is chosen are worked out on
     * whole entries; only what comes back is cut to the aspects asked for.
     */
    public static Answer of(Address catalogue, String version, Catalogue whole, Map<Address, Entry> all,
            Lookup lookup) {
        Address request = lookup.address();
        List<Candidate> matched = new ArrayList<>();
        Set<Address> seen = new HashSet<>();
        Stream.concat(Stream.concat(whole.capabilities().values().stream()
                                .flatMap(c -> c.versions() == null ? Stream.empty() : c.versions().stream()),
                        whole.outcomes().stream()), whole.schemas().stream())
                .filter(c -> request.matches(c.address()))
                .forEach(c -> {
                    matched.add(c);
                    if (sees(lookup, c)) {
                        seen.add(c.address());
                    }
                });
        if (all != null) {
            // Models are entries like any other (spec 05, section 24), though the typed view doesn't hold them.
            all.values().stream().filter(e -> e.sort() == Aspects.Sort.MODEL)
                    .map(e -> (Candidate) e::address)
                    .filter(c -> request.matches(c.address()))
                    .forEach(c -> {
                        matched.add(c);
                        seen.add(c.address());
                    });
        }

        Catalogue entries;
        List<Entry> wire = null;
        if (all != null) {
            Set<Address> parents = new HashSet<>();
            seen.forEach(a -> {
                if (Aspects.Sort.of(a) == Aspects.Sort.VERSION) {
                    parents.add(Address.of(a.kind(), a.name()));
                }
            });
            wire = new ArrayList<>();
            for (Entry e : all.values()) {
                if (seen.contains(e.address()) || parents.contains(e.address())) {
                    wire.add(e.only(lookup.aspects()));
                }
            }
            entries = Entries.catalogue(wire, null, "the answer to " + lookup);
        } else {
            entries = typed(whole, seen);
        }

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
        return new Answer(catalogue, version, lookup, entries, wire, chosen, warnings, noMatch);
    }

    private static boolean sees(Lookup lookup, Candidate c) {
        return lookup.tooling() || c.visibility().allows(lookup.caller(), lookup.use());
    }

    private static Catalogue typed(Catalogue whole, Set<Address> seen) {
        Map<String, Catalogue.Capability> caps = new LinkedHashMap<>();
        whole.capabilities().forEach((name, c) -> {
            List<Catalogue.Version> kept = c.versions() == null ? List.of()
                    : c.versions().stream().filter(v -> seen.contains(v.address())).toList();
            if (!kept.isEmpty()) {
                caps.put(name, new Catalogue.Capability(c.kind(), c.description(), kept));
            }
        });
        return new Catalogue(caps, whole.outcomes().stream().filter(o -> seen.contains(o.address())).toList(),
                whole.schemas().stream().filter(s -> seen.contains(s.address())).toList(), null);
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

    /** The aspect {@code name} of the entry at {@code address}, as it came back, if it did. */
    public Optional<com.fasterxml.jackson.databind.JsonNode> aspect(Address address, String name) {
        if (wire == null) {
            return Optional.empty();
        }
        return wire.stream().filter(e -> e.address().equals(address)).findFirst()
                .map(e -> e.aspects().get(name)).map(Aspect::body);
    }

    /** The capability version at exactly {@code address}, among the entries. */
    public Optional<Catalogue.Version> version(Address address) {
        return entries.find(address.name(), address);
    }
}
