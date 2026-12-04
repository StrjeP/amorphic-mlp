package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Collections;
import java.util.Objects;
import java.util.TreeMap;

/**
 * An action's contract, after Bertrand Meyer, with the data named so a plan can become a recipe.
 *
 * <ul>
 *   <li>{@code request}: the schema of the primary aspect the action is sent.</li>
 *   <li>{@code requires}: each field of that request and the clause its value must satisfy. The caller (the planner)
 *       must not schedule the action unless every one holds.</li>
 *   <li>{@code ensures}: each field of the reply and the clause its value then satisfies. If one doesn't, the action
 *       is at fault.</li>
 * </ul>
 * The invariant is the framework's: facts held stay held.
 */
public record Contract(Address request, Map<String, Clause> requires, Map<String, Clause> ensures) {

    public Contract {
        Objects.requireNonNull(request, "a contract names the request schema the action is sent");
        if (!request.isPinned()) {
            throw new IllegalArgumentException(request + ": the request schema must name one version");
        }
        requires = fields(requires, "requires");
        ensures = fields(ensures, "ensures");
        if (ensures.isEmpty()) {
            throw new IllegalArgumentException("a contract must ensure something");
        }
    }

    private static Map<String, Clause> fields(Map<String, Clause> given, String what) {
        Map<String, Clause> out = new TreeMap<>(given == null ? Map.of() : given);
        out.forEach((field, clause) -> {
            if (field == null || field.isBlank() || field.contains(".")) {
                throw new IllegalArgumentException(what + ": '" + field + "' is not a plain field name");
            }
            Objects.requireNonNull(clause, what + " " + field);
        });
        return Collections.unmodifiableMap(out);
    }

    public Collection<Clause> required() {
        return requires.values();
    }

    public Collection<Clause> ensured() {
        return ensures.values();
    }

    /**
     * Meyer's subcontracting rule: this contract may stand in for {@code earlier} only if it is sent the same request,
     * requires no more and ensures no less, field by field. No faults means it may.
     */
    public List<String> substitutionFaults(Contract earlier) {
        List<String> faults = new ArrayList<>();
        if (!request.equals(earlier.request)) {
            faults.add("is sent " + request + " instead of " + earlier.request);
        }
        List<String> more = new ArrayList<>();
        requires.forEach((field, clause) -> {
            Clause was = earlier.requires.get(field);
            if (was == null || !Facts.of(List.of(was)).satisfy(clause)) {
                more.add(field + " (" + clause + ")");
            }
        });
        if (!more.isEmpty()) {
            faults.add("requires more: " + String.join(", ", more));
        }
        List<String> less = new ArrayList<>();
        earlier.ensures.forEach((field, clause) -> {
            Clause now = ensures.get(field);
            if (now == null || !Facts.of(List.of(now)).satisfy(clause)) {
                less.add(field + " (" + clause + ")");
            }
        });
        if (!less.isEmpty()) {
            faults.add("ensures less: " + String.join(", ", less));
        }
        return faults;
    }
}
