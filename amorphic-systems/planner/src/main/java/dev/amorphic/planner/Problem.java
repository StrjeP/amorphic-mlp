package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Preference;
import dev.amorphic.addressing.Resolver;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A planning request. {@code name} says what the plan is for (its plans are addressed {@code pkg:plan/<name>?hash=...});
 * for a plan that becomes a recipe, the outcome's name. {@code have} names each field of the input and the clause it satisfies; {@code want} is the
 * clauses the result must satisfy, read like a postcondition the whole plan must ensure. {@code catalogued} is every action version the catalogue lists, {@code available} the
 * versions the inventory sees ready, and {@code catalogueVersion} names the catalogue they came from.
 */
public record Problem(String name, Map<String, Clause> have, Set<Clause> want, List<Action> catalogued, Set<Address> available,
        String catalogueVersion) {

    public Problem {
        Address.of(Plan.KIND, name); // a bad name fails here
        have = Map.copyOf(have);
        want = Set.copyOf(want);
        if (want.isEmpty()) {
            throw new IllegalArgumentException("a problem must want something");
        }
        catalogued = List.copyOf(catalogued);
        available = Set.copyOf(available);
        Objects.requireNonNull(catalogueVersion, "catalogueVersion");
        Set<Address> seen = new HashSet<>();
        for (Action a : catalogued) {
            if (!seen.add(a.address())) {
                throw new IllegalArgumentException(a.address() + " is listed twice");
            }
        }
        List<String> faults = contractFaults(catalogued);
        if (!faults.isEmpty()) {
            throw new IllegalArgumentException("versions break their contracts:\n  " + String.join("\n  ", faults));
        }
    }

    /**
     * Within a major version, each version must keep the contract of every earlier one (Meyer's subcontracting
     * rule). Withdrawn versions are left out: withdrawing one is how a broken contract is put right.
     */
    public static List<String> contractFaults(List<Action> catalogued) {
        List<String> faults = new ArrayList<>();
        List<Action> kept = catalogued.stream().filter(a -> !a.isWithdrawn())
                .sorted(Comparator.comparing((Action a) -> a.address().version().orElseThrow()))
                .toList();
        for (int i = 0; i < kept.size(); i++) {
            for (int j = 0; j < i; j++) {
                Action earlier = kept.get(j);
                Action later = kept.get(i);
                if (!later.name().equals(earlier.name()) || later.major() != earlier.major()) {
                    continue;
                }
                for (String f : later.contract().substitutionFaults(earlier.contract())) {
                    faults.add(later + " cannot stand in for " + earlier + ": " + f);
                }
            }
        }
        return faults;
    }

    /**
     * The versions the planner may use: per action, major and implementation, the highest that is available, not
     * withdrawn and built.
     */
    public List<Action> usable() {
        return chosen(catalogued.stream().filter(a -> available.contains(a.address())).toList());
    }

    /** The same, as if everything not withdrawn and built were running: what deploying could make possible. */
    List<Action> deployable() {
        return chosen(catalogued);
    }

    private static List<Action> chosen(List<Action> candidates) {
        Map<String, Address> requests = new LinkedHashMap<>();
        for (Action a : candidates) {
            Address request = a.address().at(a.major() + ".*"); // keeps qualifiers: one choice per implementation
            requests.putIfAbsent(request.toString(), request);
        }
        List<Action> out = new ArrayList<>();
        for (Address request : requests.values()) {
            Resolver.resolve(request, candidates, Preference.HIGHEST_VERSION).chosen().ifPresent(out::add);
        }
        return out;
    }

    public Optional<Action> action(String address) {
        Address wanted = Address.parse(address);
        return catalogued.stream().filter(a -> a.address().equals(wanted)).findFirst();
    }
}
