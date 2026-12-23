package dev.amorphic.expectation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where a version is meant to differ from the one it replaces: a fix that is meant to change the result (decision 10
 * of the data pipeline plan). It says so in words for a person, always; names the columns of the result that may
 * differ; and, where one can be written, gives a rule over the input rows that accounts for the difference
 * ({@code field = value}). Rows a person has signed off are kept with it ({@code validated}), and a version with any is
 * validated by hand.
 *
 * <p>Comparing a result with the one it replaces, row by row ({@link #classify}): a row that differs only in the
 * declared columns is <b>expected</b> when what the rule's rows account for matches the change, <b>signed off</b>
 * when a person has, and otherwise <b>to sign off</b>, shown with both figures. A row that differs anywhere else, or is
 * in only one of the two, is <b>unexplained</b>: the version said nothing about it.
 */
public record Differs(String description, List<String> columns, String rule, List<SignOff> validated) {

    /** Rows a person signed off for one cycle: each row by its key, who, and why. */
    public record SignOff(String cycle, List<String> rows, String by, String why) {

        public SignOff {
            rows = List.copyOf(rows);
        }
    }

    public enum Kind {
        EXPECTED, SIGNED_OFF, TO_SIGN_OFF, UNEXPLAINED;

        public String word() {
            return name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        }
    }

    /**
     * A row that differs: its key (as text), how it is explained, what it was and is in the columns that differ (a
     * missing side is null), what the rule accounts for there, and why, in words.
     */
    public record Row(String key, Kind kind, Map<String, String> was, Map<String, String> now,
            Map<String, BigDecimal> accounted, String why) {}

    public Differs {
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("a version that differs says how, in words");
        }
        columns = List.copyOf(columns);
        validated = validated == null ? List.of() : List.copyOf(validated);
        if (rule != null && !rule.contains("=")) {
            throw new IllegalArgumentException("a rule is <field> = <value>, such as 'refund = true': '" + rule + "'");
        }
    }

    /** The field the rule reads, or null if there is no rule. */
    public String ruleField() {
        return rule == null ? null : rule.substring(0, rule.indexOf('=')).strip();
    }

    /** Whether the rule selects {@code row} (input field to value): its field holds exactly the rule's value. */
    public boolean selects(Map<String, String> row) {
        return rule != null && rule.substring(rule.indexOf('=') + 1).strip().equals(row.get(ruleField()));
    }

    /** Whether a person has signed off rows of this version: it is validated by hand. */
    public boolean validatedByHand() {
        return !validated.isEmpty();
    }

    /** This declaration with {@code signOff} kept. */
    public Differs signedOff(SignOff signOff) {
        List<SignOff> all = new ArrayList<>(validated);
        all.add(signOff);
        return new Differs(description, columns, rule, all);
    }

    /**
     * Compares {@code now} with {@code was}, rows of one cycle each keyed by {@code key} (a key is its columns' values,
     * joined by ", "), and returns every row that differs, sorted into its kind. {@code accounted} says, per key and
     * declared column, how much the rule's rows account for there (the caller knows how its rows make the figures);
     * a declared column that changes by exactly that is expected.
     */
    public List<Row> classify(String cycle, List<String> key, List<Map<String, String>> was,
            List<Map<String, String>> now, Map<String, Map<String, BigDecimal>> accounted) {
        Map<String, Map<String, String>> before = byKey(key, was);
        Map<String, Map<String, String>> after = byKey(key, now);
        Set<String> keys = new LinkedHashSet<>(before.keySet());
        keys.addAll(after.keySet());
        Set<String> signedOff = new java.util.HashSet<>();
        validated.stream().filter(s -> s.cycle().equals(cycle)).forEach(s -> signedOff.addAll(s.rows()));
        List<Row> out = new ArrayList<>();
        for (String k : keys) {
            Map<String, String> b = before.get(k);
            Map<String, String> a = after.get(k);
            if (b == null || a == null) {
                out.add(new Row(k, Kind.UNEXPLAINED, b, a, Map.of(), "only in the " + (b == null ? "new" : "old")
                        + " result"));
                continue;
            }
            Map<String, String> wasHere = new LinkedHashMap<>();
            Map<String, String> nowHere = new LinkedHashMap<>();
            for (String column : b.keySet()) {
                if (!key.contains(column) && !java.util.Objects.equals(b.get(column), a.get(column))) {
                    wasHere.put(column, b.get(column));
                    nowHere.put(column, a.get(column));
                }
            }
            if (wasHere.isEmpty()) {
                continue;
            }
            List<String> outside = wasHere.keySet().stream().filter(c -> !columns.contains(c)).toList();
            if (!outside.isEmpty()) {
                out.add(new Row(k, Kind.UNEXPLAINED, wasHere, nowHere, Map.of(), String.join(" and ", outside)
                        + " changed, where the version doesn't say it differs"));
                continue;
            }
            Map<String, BigDecimal> account = accounted.getOrDefault(k, Map.of());
            List<String> moves = new ArrayList<>();
            boolean all = true;
            for (String column : wasHere.keySet()) {
                BigDecimal moved = number(nowHere.get(column)).subtract(number(wasHere.get(column)));
                BigDecimal by = account.getOrDefault(column, BigDecimal.ZERO);
                boolean matches = moved.compareTo(by) == 0;
                all &= matches;
                moves.add(column + " moved by " + moved.toPlainString() + (rule == null ? ""
                        : "; " + rule + " accounts for " + by.toPlainString()
                                + (matches ? "" : ", leaving " + moved.subtract(by).toPlainString())));
            }
            String why = String.join("; ", moves);
            Kind kind = all && rule != null ? Kind.EXPECTED : signedOff.contains(k) ? Kind.SIGNED_OFF : Kind.TO_SIGN_OFF;
            out.add(new Row(k, kind, wasHere, nowHere, account, why));
        }
        return out;
    }

    private static Map<String, Map<String, String>> byKey(List<String> key, List<Map<String, String>> rows) {
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        rows.forEach(r -> out.put(String.join(", ", key.stream().map(r::get).toList()), r));
        return out;
    }

    private static BigDecimal number(String text) {
        try {
            return new BigDecimal(text);
        } catch (RuntimeException e) {
            return BigDecimal.ZERO;
        }
    }

    public ObjectNode json() {
        ObjectNode o = JsonNodeFactory.instance.objectNode();
        o.put("description", description);
        ArrayNode c = o.putArray("columns");
        columns.forEach(c::add);
        if (rule != null) {
            o.put("rule", rule);
        }
        if (!validated.isEmpty()) {
            ArrayNode v = o.putArray("validated");
            for (SignOff s : validated) {
                ObjectNode one = v.addObject().put("cycle", s.cycle());
                s.rows().forEach(one.putArray("rows")::add);
                one.put("by", s.by()).put("why", s.why());
            }
        }
        return o;
    }

    public static Differs read(JsonNode n) {
        List<String> columns = new ArrayList<>();
        n.path("columns").forEach(c -> columns.add(c.asText()));
        List<SignOff> validated = new ArrayList<>();
        n.path("validated").forEach(v -> {
            List<String> rows = new ArrayList<>();
            v.path("rows").forEach(r -> rows.add(r.asText()));
            validated.add(new SignOff(v.path("cycle").asText(), rows, v.path("by").asText(), v.path("why").asText()));
        });
        return new Differs(n.path("description").asText(null), columns, n.path("rule").asText(null), validated);
    }
}
