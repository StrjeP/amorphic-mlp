package dev.amorphic.expectation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How long a replaced recipe is held as the fallback, per cycle (decision 21 of the data pipeline plan): for each
 * cycle, how many clean runs in a row the recipe that replaced it needs before the fallback for that cycle is let go,
 * and a ceiling: that many of the cycle's runs without being let go takes the unhappy path. The {@code fallback} of an
 * expectation, on the recipe that would be held:
 *
 * <pre>{ "daily": { "clean": 7, "ceiling": 30 }, "month-end": { "clean": 2, "ceiling": 4 } }</pre>
 *
 * <p>A run that isn't clean resets its cycles' counts; once a cycle is let go it stays let go.
 */
public record Fallback(Map<String, Hold> cycles) {

    /** Clean runs in a row needed to let the cycle go, and the most of the cycle's runs to wait for them. */
    public record Hold(int clean, int ceiling) {

        public Hold {
            if (clean < 1 || ceiling < clean) {
                throw new IllegalArgumentException("a fallback needs one clean run or more, within a ceiling no lower");
            }
        }
    }

    /** One run of the recipe that replaced the fallback: the day, and whether it was clean. */
    public record Run(LocalDate day, boolean clean) {}

    /**
     * Where one cycle stands: its runs so far, the clean ones in a row (at the end), whether it has been let go (and on
     * which day), and whether the ceiling was reached first.
     */
    public record Cycle(String cycle, Hold hold, int runs, int cleanInARow, LocalDate letGo, boolean ceilingReached) {

        public boolean released() {
            return letGo != null;
        }
    }

    public Fallback {
        Map<String, Hold> ordered = new LinkedHashMap<>();
        for (String c : Cycles.ALL) {
            if (cycles != null && cycles.containsKey(c)) {
                ordered.put(c, cycles.get(c));
            }
        }
        if (cycles != null) {
            cycles.keySet().forEach(Cycles::check);
        }
        if (ordered.isEmpty()) {
            throw new IllegalArgumentException("a fallback is held for one cycle or more");
        }
        cycles = java.util.Collections.unmodifiableMap(ordered);
    }

    /** Where each cycle stands after {@code runs}, oldest first. */
    public List<Cycle> judge(List<Run> runs) {
        List<Cycle> out = new ArrayList<>();
        cycles.forEach((cycle, hold) -> {
            int count = 0;
            int inARow = 0;
            LocalDate letGo = null;
            for (Run r : runs) {
                if (!Cycles.of(r.day()).contains(cycle)) {
                    continue;
                }
                count++;
                inARow = r.clean() ? inARow + 1 : 0;
                if (letGo == null && inARow >= hold.clean()) {
                    letGo = r.day();
                }
            }
            out.add(new Cycle(cycle, hold, count, inARow, letGo, letGo == null && count >= hold.ceiling()));
        });
        return out;
    }

    /** Whether every cycle has been let go: the fallback can be retired. */
    public boolean released(List<Run> runs) {
        return judge(runs).stream().allMatch(Cycle::released);
    }

    public ObjectNode json() {
        ObjectNode o = JsonNodeFactory.instance.objectNode();
        cycles.forEach((c, h) -> o.putObject(c).put("clean", h.clean()).put("ceiling", h.ceiling()));
        return o;
    }

    public static Fallback read(JsonNode n) {
        Map<String, Hold> cycles = new LinkedHashMap<>();
        n.properties().forEach(e -> cycles.put(e.getKey(),
                new Hold(e.getValue().path("clean").asInt(), e.getValue().path("ceiling").asInt())));
        return new Fallback(cycles);
    }
}
