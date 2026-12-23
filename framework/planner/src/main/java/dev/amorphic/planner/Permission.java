package dev.amorphic.planner;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What something run by others may be sent, and for which uses: who signed that, when, and on what terms. The body of a
 * {@code permission} aspect:
 *
 * <pre>{ "uses": ["eval", "shadow"], "by": "the head cook", "on": "2026-12-01",
 *   "instead": { "pkg:schema/recipe@1.0": "pkg:schema/recipe-card@1.0 is unsigned" } }</pre>
 *
 * <p>{@code instead} is the terms: in place of the first schema, only data satisfying the clause may be sent. The terms can
 * stand before anybody has signed (no uses yet), so that a plan can already be made that keeps them.
 *
 * <p>A version's contract says what it needs to do its work, and is the same whoever runs it. The terms belong to who runs
 * it, so they are kept apart, and put together with the contract when a plan is made ({@link #on}).
 */
public record Permission(Set<Use> uses, String by, LocalDate on, Map<Address, Clause> instead) {

    public enum Use {
        /** Cases kept for testing. */
        EVAL,
        /** Real ones, with the answer compared and never used. */
        SHADOW,
        /** Real ones, with the answer used. */
        SERVE;

        public String word() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Use of(String word) {
            for (Use u : values()) {
                if (u.word().equals(word)) {
                    return u;
                }
            }
            throw new IllegalArgumentException("'" + word + "' isn't a use; say eval, shadow or serve");
        }
    }

    public Permission {
        uses = uses == null || uses.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(uses));
        instead = instead == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(instead));
        if (!uses.isEmpty() && (by == null || by.isBlank() || on == null)) {
            throw new IllegalArgumentException("a permission says who signed it and when");
        }
    }

    public static Permission read(JsonNode body) {
        List<Use> uses = new ArrayList<>();
        body.path("uses").forEach(u -> uses.add(Use.of(u.asText())));
        Map<Address, Clause> instead = new LinkedHashMap<>();
        body.path("instead").properties().forEach(e -> instead.put(Address.parse(e.getKey()), Clause.parse(e.getValue().asText())));
        return new Permission(Set.copyOf(uses), body.path("by").asText(null),
                body.hasNonNull("on") ? LocalDate.parse(body.path("on").asText()) : null, instead);
    }

    public boolean covers(Use use) {
        return uses.contains(use);
    }

    /** {@code contract} on these terms: each field that would be sent what they rule out is sent what they allow instead. */
    public Contract on(Contract contract) {
        Map<String, Clause> requires = new LinkedHashMap<>();
        contract.requires().forEach((field, clause) -> requires.put(field, instead.getOrDefault(clause.schema(), clause)));
        return requires.equals(contract.requires()) ? contract
                : new Contract(contract.request(), requires, contract.ensures(), contract.kind(), contract.keeps());
    }
}
