package dev.amorphic.planner;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import dev.amorphic.addressing.Address;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * An action's contract, after Bertrand Meyer, with the data named so a plan can become a recipe.
 *
 * <ul>
 *   <li>{@code request}: the schema of the primary aspect the action is sent.</li>
 *   <li>{@code requires}: each field of that request and the clause its value must satisfy. The caller (the planner)
 *       must not schedule the action unless every one holds.</li>
 *   <li>{@code ensures}: each field of the reply and the clause its value then satisfies. If one doesn't, the action
 *       is at fault.
 *       A transform whose reply is one thing, with no field to name it by, ensures {@link #WHOLE}: the reply itself.</li>
 *   <li>{@code kind}: a {@link Kind#CHECK check} passes its data through untouched or stops the run, so each field it
 *       ensures is the very dataset it was sent in the field of that name, now known to hold more: what it ensures
 *       is <em>found</em> on the data, not made so. An {@link Kind#UPDATE update} also passes the same dataset
 *       through, but changes it to make what it ensures true (washing a pan). A {@link Kind#TRANSFORM transform}
 *       (the default) makes new data, holding only what it ensures and keeps. What an update or a transform ensures
 *       is <em>claimed</em>: it holds on every run.</li>
 *   <li>{@code keeps}: for a transform, the conditions an output keeps from its inputs (Meyer's frame rule): a kept
 *       condition holds on the output when every input named holds it. A merge of two deduplicated lists keeps
 *       nothing about duplicates, since the same row can come from both, so its contract doesn't say it keeps that.</li>
 * </ul>
 * The invariant is the framework's: facts held stay held. A transform never changes the data it was sent.
 */
public record Contract(Address request, Map<String, Clause> requires, Map<String, Clause> ensures, Kind kind,
        Map<String, Keep> keeps) {

    /** The field that stands for a whole reply: a step that ensures it gives a dataset known by the step's name alone. */
    public static final String WHOLE = "*";

    /** Whether an action confirms its data, changes it in place, or makes new data. */
    public enum Kind {
        CHECK, UPDATE, TRANSFORM;

        /** "a check", "an update", "a transform". */
        public String article() {
            return (this == UPDATE ? "an " : "a ") + text();
        }

        @JsonCreator
        public static Kind of(String text) {
            try {
                return valueOf(text.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("a contract's kind is check or transform, not '" + text + "'");
            }
        }

        @JsonValue
        public String text() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * What a transform's output keeps from its inputs: each condition named holds on the output when every field
     * in {@code from} held it.
     */
    public record Keep(List<String> from, SortedSet<String> conditions) {
        public Keep {
            if (from == null || from.isEmpty()) {
                throw new IllegalArgumentException("a keep names the fields it keeps from");
            }
            from = List.copyOf(new TreeSet<>(from));
            if (conditions == null || conditions.isEmpty()) {
                throw new IllegalArgumentException("a keep names the conditions it keeps");
            }
            conditions = Collections.unmodifiableSortedSet(new TreeSet<>(conditions));
        }

        public static Keep of(List<String> from, Collection<String> conditions) {
            return new Keep(from, new TreeSet<>(conditions));
        }
    }

    public Contract(Address request, Map<String, Clause> requires, Map<String, Clause> ensures) {
        this(request, requires, ensures, Kind.TRANSFORM, Map.of());
    }

    public Contract {
        Objects.requireNonNull(request, "a contract names the request schema the action is sent");
        if (!request.isPinned()) {
            throw new IllegalArgumentException(request + ": the request schema must name one version");
        }
        requires = fields(requires, "requires");
        ensures = fields(ensures, "ensures");
        if (requires.containsKey(WHOLE)) {
            throw new IllegalArgumentException("requires: an action is sent its data field by field, so '" + WHOLE
                    + "' can only be ensured");
        }
        if (ensures.isEmpty()) {
            throw new IllegalArgumentException("a contract must ensure something");
        }
        kind = kind == null ? Kind.TRANSFORM : kind;
        keeps = Collections.unmodifiableMap(new TreeMap<>(keeps == null ? Map.of() : keeps));
        if (kind != Kind.TRANSFORM) {
            String a = kind == Kind.CHECK ? "a check" : "an update";
            for (Map.Entry<String, Clause> e : ensures.entrySet()) {
                Clause sent = requires.get(e.getKey());
                if (sent == null || !sent.schema().equals(e.getValue().schema())) {
                    throw new IllegalArgumentException(a + " passes its data through, so it ensures only fields it"
                            + " is sent, of the same schema; '" + e.getKey() + "' isn't one");
                }
            }
            if (!keeps.isEmpty()) {
                throw new IllegalArgumentException(a + " keeps everything its data held; only a transform says"
                        + " what it keeps");
            }
        }
        for (Map.Entry<String, Keep> e : keeps.entrySet()) {
            if (!ensures.containsKey(e.getKey())) {
                throw new IllegalArgumentException("keeps: '" + e.getKey() + "' isn't a field the contract ensures");
            }
            for (String f : e.getValue().from()) {
                if (!requires.containsKey(f)) {
                    throw new IllegalArgumentException("keeps: '" + e.getKey() + "' keeps from '" + f
                            + "', which the contract doesn't require");
                }
            }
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

    /** Whether the action only confirms its data: passes it through untouched or stops the run. */
    public boolean isCheck() {
        return kind == Kind.CHECK;
    }

    /** Whether each field the action ensures is the dataset it was sent: a check or an update. */
    public boolean passesThrough() {
        return kind != Kind.TRANSFORM;
    }

    /**
     * Meyer's subcontracting rule: this contract may stand in for {@code earlier} only if it is sent the same request,
     * is the same kind, requires no more and ensures no less, field by field, and keeps no less. No faults means it
     * may.
     */
    public List<String> substitutionFaults(Contract earlier) {
        List<String> faults = new ArrayList<>();
        if (!request.equals(earlier.request)) {
            faults.add("is sent " + request + " instead of " + earlier.request);
        }
        if (kind != earlier.kind) {
            faults.add("is " + kind.article() + " instead of " + earlier.kind.article());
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
        List<String> keepsLess = new ArrayList<>();
        earlier.keeps.forEach((field, keep) -> {
            Keep now = keeps.get(field);
            if (now == null || !keep.from().containsAll(now.from()) || !now.conditions().containsAll(keep.conditions())) {
                keepsLess.add(field + " (" + String.join(", ", keep.conditions()) + " from "
                        + String.join(", ", keep.from()) + ")");
            }
        });
        if (!keepsLess.isEmpty()) {
            faults.add("keeps less: " + String.join(", ", keepsLess));
        }
        return faults;
    }
}
