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
 * versions the inventory sees ready, and {@code catalogueChangeNumber} names the catalogue they came from.
 *
 * <p>{@code weigh} names the cost measures that matter, in order ({@link Cost#weighed}): a plan is cheaper when the
 * first is smaller, the next breaks a tie, and fewest steps breaks the last. Empty means fewest steps alone.
 *
 * <p>{@code passed} is the evidence that checks pass ({@link Passed}): a plan may rest on a check to find a fact
 * nothing earlier claims only where this evidence covers it.
 *
 * <p>{@code inProcess} names the available versions that run in the caller's own process (the inventory's word): only
 * those can share a pass ({@link Bundle}).
 *
 * <p>{@code stopsHandled} says that a run a check stops has somewhere to go (a person, say), so a plan may rest on a check
 * without evidence that it always passes.
 */
public record Problem(String name, Map<String, Clause> have, Set<Clause> want, List<Action> catalogued, Set<Address> available,
        String catalogueChangeNumber, List<String> weigh, List<Passed> passed, Set<Address> inProcess,
        boolean stopsHandled) {

    public Problem(String name, Map<String, Clause> have, Set<Clause> want, List<Action> catalogued,
            Set<Address> available, String catalogueChangeNumber, List<String> weigh, List<Passed> passed, Set<Address> inProcess) {
        this(name, have, want, catalogued, available, catalogueChangeNumber, weigh, passed, inProcess, false);
    }

    public Problem(String name, Map<String, Clause> have, Set<Clause> want, List<Action> catalogued,
            Set<Address> available, String catalogueChangeNumber, List<String> weigh, List<Passed> passed) {
        this(name, have, want, catalogued, available, catalogueChangeNumber, weigh, passed, Set.of());
    }

    public Problem(String name, Map<String, Clause> have, Set<Clause> want, List<Action> catalogued,
            Set<Address> available, String catalogueChangeNumber) {
        this(name, have, want, catalogued, available, catalogueChangeNumber, List.of());
    }

    public Problem(String name, Map<String, Clause> have, Set<Clause> want, List<Action> catalogued,
            Set<Address> available, String catalogueChangeNumber, List<String> weigh) {
        this(name, have, want, catalogued, available, catalogueChangeNumber, weigh, List.of());
    }

    public Problem {
        weigh = List.copyOf(weigh == null ? List.of() : weigh);
        passed = List.copyOf(passed == null ? List.of() : passed);
        inProcess = Set.copyOf(inProcess == null ? Set.of() : inProcess);
        Address.of(Plan.KIND, name); // a bad name fails here
        have = Map.copyOf(have);
        want = Set.copyOf(want);
        if (want.isEmpty()) {
            throw new IllegalArgumentException("a problem must want something");
        }
        catalogued = List.copyOf(catalogued);
        available = Set.copyOf(available);
        Objects.requireNonNull(catalogueChangeNumber, "catalogueChangeNumber");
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
     * rule). Withdrawn versions are left out: withdrawing one is how a broken contract is put right. It is about what the
     * catalogue says of each, so one that was shown to do more doesn't ask more of the others.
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
                for (String f : later.listed().substitutionFaults(earlier.listed())) {
                    faults.add(later + " cannot stand in for " + earlier + ": " + f);
                }
            }
        }
        return faults;
    }

    /**
     * Whether a plan may rest on {@code found}: a check that found it, with evidence that it passes on such data, or with
     * somewhere for a stopped run to go.
     */
    public boolean mayRelyOn(Action check, Datasets.Found found) {
        return stopsHandled || passed.stream().anyMatch(p -> p.covers(check, found.before()));
    }

    /**
     * The versions the planner may use: per action, major and implementation, the highest that is available, not
     * withdrawn, not deprecated and built.
     */
    public List<Action> usable() {
        return chosen(current().stream().filter(a -> available.contains(a.address())).toList());
    }

    /** The same, as if everything that may be used were running: what deploying could make possible. */
    List<Action> deployable() {
        return chosen(current());
    }

    /** The same again, with the deprecated ones: what there would be if nobody had found anything wrong with them. */
    List<Action> withDeprecated() {
        return chosen(catalogued);
    }

    /** A plan is something new, so it doesn't rest on what is deprecated, even if that is still running. */
    private List<Action> current() {
        return catalogued.stream().filter(a -> !a.deprecated()).toList();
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
