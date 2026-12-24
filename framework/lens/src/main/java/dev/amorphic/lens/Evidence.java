package dev.amorphic.lens;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.envelope.Aspect;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What shows that a lens can be trusted (spec 08, section 8): that it shows enough, and that it shows no more.
 *
 * @param on       the day the evidence is worked out for, so that an age doesn't change it
 * @param examples for this item, the purpose needs to see this
 * @param pairs    two items that differ only in something left out must look exactly the same
 */
public record Evidence(LocalDate on, List<Example> examples, List<Pair> pairs) {

    /**
     * @param expected what has to be seen, by {@code <aspect>.<detail>}; null for something that isn't recorded, and has
     *                 to be said not to be
     */
    public record Example(Item item, Map<String, JsonNode> expected) {}

    /** The item, and another like it in everything but what is recorded at {@code place}. */
    public record Pair(Item item, String place, JsonNode instead) {}

    public Evidence {
        examples = List.copyOf(examples);
        pairs = List.copyOf(pairs);
    }

    /** Everything wrong with {@code lens}, or with this evidence for it; empty if it passes. */
    public List<String> faults(Lens lens) {
        List<String> faults = new ArrayList<>();
        enough(lens, faults);
        noMore(lens, faults);
        unsaid(lens, faults);
        return faults;
    }

    /** What the evidence came to, as those asked to agree are shown it. */
    List<String> inWords() {
        return List.of(examples.size() + (examples.size() == 1 ? " example shows" : " examples show")
                + " what is needed", pairs.size() + (pairs.size() == 1 ? " pair" : " pairs")
                + " differing only in something left out: each looks the same");
    }

    private void enough(Lens lens, List<String> faults) {
        Set<String> shown = new LinkedHashSet<>();
        for (Example example : examples) {
            Map<String, View.Seen> seen = lens.see(example.item(), on);
            example.expected().forEach((name, expected) -> {
                Detail detail = detail(seen, name);
                if (detail == null) {
                    faults.add(name + " isn't something the lens shows");
                } else if (expected == null && !detail.equals(Detail.NOT_RECORDED)) {
                    faults.add(name + " isn't recorded for " + example.item() + ", and the lens doesn't say so");
                } else if (expected != null && !(detail instanceof Detail.Shown s && s.value().equals(expected))) {
                    faults.add(name + " isn't seen as it should be for " + example.item());
                } else if (expected != null) {
                    shown.add(name);
                }
            });
        }
        lens.shows().forEach((aspect, part) -> part.needs().stream().map(need -> aspect + "." + need)
                .filter(need -> !shown.contains(need))
                .forEach(need -> faults.add("no example shows " + need + ", which the purpose needs")));
    }

    private void noMore(Lens lens, List<String> faults) {
        for (Pair pair : pairs) {
            Path place = new Path(pair.place());
            if (lens.reads().contains(place.aspect())
                    && lens.leavesOut().keySet().stream().noneMatch(out -> out.covers(place))) {
                faults.add("a pair differs in " + place + ", which the lens doesn't say that it leaves out");
            } else if (pair.item().at(place).isMissingNode() || pair.item().at(place).equals(pair.instead())) {
                faults.add("a pair is meant to differ in " + place + ", and doesn't");
            } else if (!lens.see(pair.item(), on).equals(lens.see(other(pair, place), on))) {
                faults.add("changing " + place + " changes what is seen, so the lens lets something through");
            }
        }
        lens.leavesOut().keySet().stream()
                .filter(out -> pairs.stream().noneMatch(p -> out.covers(new Path(p.place()))))
                .forEach(out -> faults.add("no pair shows that " + out + " is left out"));
    }

    /** Anything recorded in an aspect the lens reads is either used or said to be left out. */
    private void unsaid(Lens lens, List<String> faults) {
        Set<Path> unsaid = new LinkedHashSet<>();
        List<Item> items = new ArrayList<>(examples.stream().map(Example::item).toList());
        items.addAll(pairs.stream().map(Pair::item).toList());
        for (Item item : items) {
            for (String aspect : lens.reads()) {
                places(new Path(aspect), item.at(new Path(aspect))).stream()
                        .filter(p -> lens.rules().noneMatch(r -> r.from().covers(p)))
                        .filter(p -> lens.leavesOut().keySet().stream().noneMatch(out -> out.covers(p)))
                        .forEach(unsaid::add);
            }
        }
        unsaid.forEach(p -> faults.add("the lens reads " + p.aspect() + ", but doesn't say that it leaves out " + p));
    }

    private static List<Path> places(Path at, JsonNode node) {
        if (!node.isObject()) {
            return node.isMissingNode() ? List.of() : List.of(at);
        }
        List<Path> all = new ArrayList<>();
        node.properties().forEach(f -> all.addAll(places(at.in(f.getKey()), f.getValue())));
        return all;
    }

    private static Detail detail(Map<String, View.Seen> seen, String name) {
        int dot = name.indexOf('.');
        View.Seen aspect = dot < 0 ? null : seen.get(name.substring(0, dot));
        return aspect == null ? null : aspect.details().get(name.substring(dot + 1));
    }

    private static Item other(Pair pair, Path place) {
        Item.Recorded was = pair.item().aspects().get(place.aspect());
        JsonNode body = was.aspect().body().deepCopy();
        List<String> within = place.within();
        if (within.isEmpty()) {
            body = pair.instead();
        } else {
            JsonNode holder = body;
            for (String name : within.subList(0, within.size() - 1)) {
                holder = holder.get(name);
            }
            ((ObjectNode) holder).set(within.getLast(), pair.instead());
        }
        Map<String, Item.Recorded> aspects = new LinkedHashMap<>(pair.item().aspects());
        aspects.put(place.aspect(), new Item.Recorded(new Aspect(was.aspect().schema(), body), was.at()));
        return new Item(pair.item().address(), pair.item().speaker(), aspects, pair.item().group());
    }
}
