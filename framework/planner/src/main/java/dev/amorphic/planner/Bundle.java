package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Steps of a plan fused into one pass over their data: a composed action nobody wrote. {@code parts} are the steps'
 * names in the plan, in order; each takes the rows the one before gives back, and only the last gives anything back
 * to the rest of the plan.
 *
 * <p>Its contract is derived from its parts: it requires what they require that no earlier part ensures (the rows
 * the first part is sent, and whatever else any part is sent), and ensures what comes out of the pass, with every
 * condition the parts made true of it on the way. It has its own address, {@code pkg:bundle/<first>-to-<last>@1.0}
 * with a hash of the parts' versions, and its own cost: the parts share one pass, so, measure by measure, it costs
 * what its costliest part costs inside a pass ({@link Fusion#cost}).
 *
 * <p>Steps fuse where each is {@link Action#isFusible fusible} and runs in-process ({@link Problem#inProcess}), each
 * after the first is sent the rows the one before gives back, those rows go nowhere else (no other step, not the
 * result), and only the last part may be an aggregate.
 */
public record Bundle(List<String> parts, Address address, Contract contract, Cost cost) {

    public static final String KIND = "bundle";

    public Bundle {
        parts = List.copyOf(parts);
        if (parts.size() < 2) {
            throw new IllegalArgumentException("a bundle fuses two steps or more");
        }
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(contract, "contract");
        cost = cost == null ? Cost.NONE : cost;
    }

    public String first() {
        return parts.get(0);
    }

    public String last() {
        return parts.get(parts.size() - 1);
    }

    /** The bundles {@code plan}'s steps make: every longest run of steps that can share a pass. */
    static List<Bundle> find(Plan plan, Problem problem) {
        List<String> names = plan.names();
        List<Action> steps = plan.steps();
        List<Map<String, String>> with = plan.with();
        Datasets held = plan.held();
        Set<String> result = new HashSet<>();
        problem.want().forEach(w -> held.candidates(w).stream().findFirst().ifPresent(result::add));
        Map<String, List<Integer>> uses = new HashMap<>();
        for (int i = 0; i < steps.size(); i++) {
            int step = i;
            with.get(i).values().forEach(source -> uses.computeIfAbsent(source, s -> new ArrayList<>()).add(step));
        }

        List<Bundle> out = new ArrayList<>();
        Set<Integer> taken = new HashSet<>();
        for (int i = 0; i < steps.size(); i++) {
            if (taken.contains(i) || !fusible(steps.get(i), problem)) {
                continue;
            }
            List<Integer> chain = new ArrayList<>(List.of(i));
            int at = i;
            while (steps.get(at).fusion().as() == Fusion.As.ROW_BY_ROW) {
                String rows = names.get(at) + "." + steps.get(at).fusion().over();
                List<Integer> by = uses.getOrDefault(rows, List.of());
                if (by.size() != 1 || result.contains(rows)) {
                    break;
                }
                int next = by.get(0);
                if (!fusible(steps.get(next), problem)
                        || !rows.equals(with.get(next).get(steps.get(next).fusion().over()))) {
                    break;
                }
                chain.add(next);
                at = next;
            }
            if (chain.size() > 1) {
                Bundle b = of(chain, names, steps, with, held);
                if (b != null) {
                    out.add(b);
                    taken.addAll(chain);
                }
            }
        }
        return List.copyOf(out);
    }

    private static boolean fusible(Action step, Problem problem) {
        return step.isFusible() && problem.inProcess().contains(step.address());
    }

    /** The bundle of these steps (indexes in the plan), or null where two parts take one field from different data. */
    private static Bundle of(List<Integer> chain, List<String> names, List<Action> steps,
            List<Map<String, String>> with, Datasets held) {
        Map<String, Clause> requires = new LinkedHashMap<>();
        Map<String, String> sources = new HashMap<>();
        for (int k = 0; k < chain.size(); k++) {
            int i = chain.get(k);
            String inside = k == 0 ? null : names.get(chain.get(k - 1)) + "." + steps.get(chain.get(k - 1)).fusion().over();
            for (Map.Entry<String, Clause> r : steps.get(i).contract().requires().entrySet()) {
                String source = with.get(i).get(r.getKey());
                if (source.equals(inside)) {
                    continue; // the rows, which stay in the pass
                }
                String earlier = sources.putIfAbsent(r.getKey(), source);
                if (earlier != null && !earlier.equals(source)) {
                    return null;
                }
                requires.merge(r.getKey(), r.getValue(), (a, b) -> Clause.of(a.schema(), union(a, b)));
            }
        }
        int last = chain.get(chain.size() - 1);
        Map<String, Clause> ensures = new LinkedHashMap<>();
        steps.get(last).contract().ensures().keySet().forEach(field ->
                held.get(Datasets.output(names.get(last), field)).ifPresent(c -> ensures.put(field, c)));
        Action head = steps.get(chain.get(0));
        Contract contract = new Contract(head.contract().request(), requires, ensures);
        Cost cost = cost(chain.stream().map(steps::get).toList());
        List<String> parts = chain.stream().map(names::get).toList();
        Address address = Address.parse("pkg:" + KIND + "/" + parts.get(0) + "-to-" + parts.get(parts.size() - 1)
                + "@1.0?hash=" + hash(chain.stream().map(i -> steps.get(i).address().toString()).toList()));
        return new Bundle(parts, address, contract, cost);
    }

    /** What these versions cost sharing one pass: measure by measure, what the costliest costs inside a pass. */
    public static Cost cost(List<Action> parts) {
        return parts.stream().map(a -> a.fusion() == null ? a.cost() : a.fusion().cost()).reduce(Cost.NONE, Cost::max);
    }

    private static Set<String> union(Clause a, Clause b) {
        Set<String> all = new java.util.TreeSet<>(a.conditions());
        all.addAll(b.conditions());
        return all;
    }

    private static String hash(List<String> parts) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(String.join("\n", parts).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
