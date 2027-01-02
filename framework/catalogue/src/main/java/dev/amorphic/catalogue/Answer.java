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
 * @param changeNumber the number of its last change when it answered
 * @param entries   every entry the request matches that the asker may have for the use asked (withdrawn and planned
 *                  included), each with only the aspects asked for, read as a typed catalogue
 * @param wire      the same entries, with each version's capability entry; null for an answer worked out in memory
 * @param chosen    the entry the catalogue resolves the request to, or null (always null for tooling)
 * @param noMatch   why nothing could be chosen, or null
 * @param referrals the catalogues this one links to that also hold what was asked, for this asker (pass 5)
 * @param referred  the answers of the catalogues followed, joined into this one by a reader ({@link #joined})
 */
public record Answer(Address catalogue, String changeNumber, Lookup asked, Catalogue entries, List<Entry> wire,
        Address chosen, List<String> warnings, String noMatch, List<Address> referrals, List<Answer> referred) {

    public Answer {
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
        wire = wire == null ? null : List.copyOf(wire);
        referrals = referrals == null ? List.of() : List.copyOf(referrals);
        referred = referred == null ? List.of() : List.copyOf(referred);
    }

    public Answer(Address catalogue, String changeNumber, Lookup asked, Catalogue entries, List<Entry> wire,
            Address chosen, List<String> warnings, String noMatch) {
        this(catalogue, changeNumber, asked, entries, wire, chosen, warnings, noMatch, null, null);
    }

    /**
     * {@code lookup} answered from the whole catalogue: {@code whole} typed, and {@code all} its entries by address (or
     * null, for a catalogue held only typed). What matches, what the asker may see and what is chosen are worked out on
     * whole entries; only what comes back is cut to the aspects asked for.
     */
    public static Answer of(Address catalogue, String changeNumber, Catalogue whole, Map<Address, Entry> all,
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
        Set<Address> specs = new HashSet<>();
        whole.capabilities().values().stream().flatMap(c -> c.specs().stream()).map(Catalogue.Spec::address)
                // What a version has to do comes back with each build of it, and by itself to whoever names it. Nobody can
                // be sent to it, so it isn't among what the request may resolve to.
                .filter(s -> request.matches(s) || seen.stream().anyMatch(v -> v.version().isPresent()
                        && v.kind().equals(s.kind()) && v.name().equals(s.name()) && CatalogueLog.bare(v).equals(s)))
                .forEach(specs::add);
        if (all != null) {
            // Definitions are entries like any other (spec 05, section 24), though the typed view doesn't hold them.
            all.values().stream().filter(e -> e.kind() == Aspects.Kind.DEFINITION)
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
            Set<Address> parents = new HashSet<>(specs);
            Stream.concat(seen.stream(), specs.stream()).forEach(a -> {
                if (Aspects.Kind.of(a) == Aspects.Kind.VERSION) {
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
            entries = typed(whole, seen, specs);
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
        List<Address> referrals = all == null ? List.of() : Links.referrals(catalogue, all.values(), lookup);
        return new Answer(catalogue, changeNumber, lookup, entries, wire, chosen, warnings, noMatch, referrals, null);
    }

    /**
     * This answer joined with the answers of the catalogues it referred the asker to (spec 05, section 32): the
     * entries of all, and the choice made again over everything given. {@code missing} says what couldn't be asked.
     */
    public Answer joined(List<Answer> others, List<String> missing) {
        Catalogue all = entries;
        for (Answer o : others) {
            all = Catalogue.join(all, o.entries());
        }
        Address chosen = this.chosen;
        List<String> warnings = new ArrayList<>(this.warnings);
        String noMatch = this.noMatch;
        if (!others.isEmpty() && !asked.tooling()) {
            List<Candidate> candidates = new ArrayList<>();
            all.capabilities().values().forEach(c -> {
                if (c.versions() != null) {
                    candidates.addAll(c.versions());
                }
            });
            candidates.addAll(all.outcomes());
            candidates.addAll(all.schemas());
            Resolution<Candidate> r = Resolver.resolve(asked.address(), candidates, Preference.HIGHEST_VERSION,
                    asked.caller(), asked.use());
            warnings.clear();
            if (r instanceof Resolution.Resolved<Candidate> ok) {
                chosen = ok.candidate().address();
                warnings.addAll(ok.warnings());
                noMatch = null;
            } else {
                chosen = null;
                noMatch = ((Resolution.NoMatch<Candidate>) r).reason();
            }
        }
        warnings.addAll(missing);
        List<Answer> referred = new ArrayList<>(this.referred);
        referred.addAll(others);
        return new Answer(catalogue, changeNumber, asked, all, wire, chosen, warnings, noMatch, referrals, referred);
    }

    /** Each catalogue this answer came from, with its change number: this one, then those followed. */
    public Map<Address, String> sources() {
        Map<Address, String> out = new LinkedHashMap<>();
        out.put(catalogue, changeNumber);
        referred.forEach(r -> out.putAll(r.sources()));
        return out;
    }

    private static boolean sees(Lookup lookup, Candidate c) {
        return lookup.tooling() || c.visibility().allows(lookup.caller(), lookup.use());
    }

    private static Catalogue typed(Catalogue whole, Set<Address> seen, Set<Address> specs) {
        Map<String, Catalogue.Capability> caps = new LinkedHashMap<>();
        whole.capabilities().forEach((name, c) -> {
            List<Catalogue.Version> kept = c.versions() == null ? List.of()
                    : c.versions().stream().filter(v -> seen.contains(v.address())).toList();
            List<Catalogue.Spec> said = c.specs().stream().filter(s -> specs.contains(s.address())).toList();
            if (!kept.isEmpty() || !said.isEmpty()) {
                caps.put(name, new Catalogue.Capability(c.kind(), c.description(), kept, said));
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
        Optional<com.fasterxml.jackson.databind.JsonNode> mine = wire == null ? Optional.empty()
                : wire.stream().filter(e -> e.address().equals(address)).findFirst()
                        .map(e -> e.aspects().get(name)).map(Aspect::body);
        if (mine.isPresent()) {
            return mine;
        }
        return referred.stream().map(r -> r.aspect(address, name)).flatMap(Optional::stream).findFirst();
    }

    /** The capability version at exactly {@code address}, among the entries. */
    public Optional<Catalogue.Version> version(Address address) {
        return entries.find(address.name(), address);
    }
}
