package dev.amorphic.expectation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * One instance put through cases whose right answers are known: how it did on each. The evidence belongs to the instance
 * that answered, not to the version it realises, since another instance of the same version may do better or worse.
 *
 * @param instance what answered, by its address ({@code pkg:instance/<name>}), or the plan or recipe that answered as a
 *                 whole; a plain name, as written before, is read as an instance's address, and so are those in
 *                 {@code beside}
 * @param realises the address it is an instance of
 * @param beside   the identities of whatever else answered in the same runs, so a difference can be put down to this one
 * @param evalSet  the address of the cases, pinned to a version of them: runs over different sets can't be compared
 */
public record EvalRun(String instance, Address realises, Set<String> beside, Address evalSet, List<Case> cases) {

    public enum Result {
        RIGHT, WRONG,
        /** The instance's own runs of the case disagree, so it counts neither way. */
        UNSTEADY
    }

    /** One case. Its {@code slice} groups cases of one kind, so harm to one kind can't hide behind a good average. */
    public record Case(String id, String slice, Result result) {

        public Case {
            if (id == null || slice == null || result == null) {
                throw new IllegalArgumentException("a case has an id, a slice and a result");
            }
        }
    }

    public EvalRun {
        if (instance == null || realises == null || evalSet == null) {
            throw new IllegalArgumentException("an eval run names what answered, what it realises and the eval set");
        }
        if (!evalSet.isPinned()) {
            throw new IllegalArgumentException("an eval run says which version of the eval set it used; got " + evalSet);
        }
        instance = who(instance);
        TreeSet<String> named = new TreeSet<>();
        if (beside != null) {
            beside.forEach(b -> named.add(who(b)));
        }
        beside = java.util.Collections.unmodifiableSet(named);
        cases = List.copyOf(cases);
        cases.stream().collect(Collectors.groupingBy(Case::id, Collectors.counting())).forEach((id, n) -> {
            if (n > 1) {
                throw new IllegalArgumentException("the run has case " + id + " twice");
            }
        });
    }

    private static final java.util.regex.Pattern PLAIN_NAME = java.util.regex.Pattern.compile("[A-Za-z0-9._-]+(/[A-Za-z0-9._-]+)?");

    /**
     * What answered, as it is kept: an instance by its address, whether written as one or by its plain name as before;
     * anything else (a plan's address, the words naming a recipe not yet tried) as it is.
     */
    public static String who(String text) {
        boolean address = text != null && text.startsWith("pkg:");
        if (text == null || (address && !text.startsWith("pkg:" + Instance.KIND + "/"))
                || (!address && !PLAIN_NAME.matcher(text).matches())) {
            return text;
        }
        try {
            return Instance.name(text).toString();
        } catch (dev.amorphic.addressing.AddressException notAnInstance) {
            return text;
        }
    }

    /** This run over some of its cases only: what two runs have in common, while one is still unfinished. */
    public EvalRun only(Set<String> ids) {
        return new EvalRun(instance, realises, beside, evalSet, cases.stream().filter(c -> ids.contains(c.id())).toList());
    }

    public ObjectNode json() {
        ObjectNode o = JsonNodeFactory.instance.objectNode().put("instance", instance)
                .put("realises", realises.toString()).put("eval-set", evalSet.toString());
        beside.forEach(o.putArray("beside")::add);
        ArrayNode all = o.putArray("cases");
        cases.forEach(c -> all.addObject().put("id", c.id()).put("slice", c.slice())
                .put("result", c.result().name().toLowerCase(Locale.ROOT)));
        return o;
    }

    public static EvalRun read(JsonNode n) {
        Set<String> beside = new TreeSet<>();
        n.path("beside").forEach(b -> beside.add(b.asText()));
        List<Case> cases = new ArrayList<>();
        n.path("cases").forEach(c -> cases.add(new Case(c.path("id").asText(null), c.path("slice").asText(null),
                Result.valueOf(c.path("result").asText().toUpperCase(Locale.ROOT)))));
        return new EvalRun(n.path("instance").asText(null), Address.parse(n.path("realises").asText()), beside,
                Address.parse(n.path("eval-set").asText()), cases);
    }

    Map<String, Case> byId() {
        return cases.stream().collect(Collectors.toMap(Case::id, Function.identity()));
    }
}
