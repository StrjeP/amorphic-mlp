package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Finds a plan by A* search. A state is the facts held; running an action adds what it ensures.
 *
 * <p>Only {@link Problem#usable() usable} versions are on offer: available, not withdrawn, built, the highest of
 * each major. Every action costs one step and there is no estimate of what's left (zero), so this finds a plan
 * with the fewest steps; iteration 2 changes only {@link #stepCost} and {@link #estimate}. Ties go to the
 * version listed first, so the same problem always gets the same plan.
 */
public final class Planner {

    private Planner() {}

    private record Node(Datasets held, Node parent, Action via, String name, Map<String, String> with, int cost,
            int priority, long order) {}

    /** One step of a plan as found: the action, the step's name, and the dataset given to each field. */
    record Found(Action action, String name, Map<String, String> with) {}

    public static PlanResult plan(Problem problem) {
        List<Action> usable = problem.usable();
        Optional<List<Found>> steps = search(problem, usable);
        if (steps.isPresent()) {
            return new PlanResult.Found(Plan.found(problem, steps.get()));
        }
        return noPlan(problem, usable);
    }

    private static Optional<List<Found>> search(Problem problem, List<Action> actions) {
        Datasets start = Datasets.of(problem.have());
        PriorityQueue<Node> frontier = new PriorityQueue<>(
                Comparator.comparingInt(Node::priority).thenComparingLong(Node::order));
        Map<Datasets, Integer> cheapest = new HashMap<>();
        long order = 0;
        frontier.add(new Node(start, null, null, null, null, 0, estimate(start, problem), order++));
        cheapest.put(start, 0);

        while (!frontier.isEmpty()) {
            Node node = frontier.poll();
            if (node.cost() > cheapest.get(node.held())) {
                continue; // reached this state more cheaply since
            }
            if (node.held().facts().satisfyAll(problem.want())) {
                return Optional.of(path(node));
            }
            List<String> taken = names(node);
            for (Action action : actions) {
                String name = Datasets.stepName(action, taken);
                for (Map<String, String> with : node.held().choices(action)) {
                    Datasets.Applied applied = node.held().apply(name, action, with);
                    if (!applied.newSomething()) {
                        continue; // would ensure nothing new
                    }
                    Datasets next = applied.after();
                    int cost = node.cost() + stepCost(action);
                    Integer known = cheapest.get(next);
                    if (known != null && known <= cost) {
                        continue;
                    }
                    cheapest.put(next, cost);
                    frontier.add(new Node(next, node, action, name, with, cost, cost + estimate(next, problem), order++));
                }
            }
        }
        return Optional.empty();
    }

    private static List<String> names(Node node) {
        List<String> out = new ArrayList<>();
        for (Node n = node; n.via() != null; n = n.parent()) {
            out.add(n.name());
        }
        return out;
    }

    private static int stepCost(Action action) {
        return 1;
    }

    /** A lower bound on the cost still to pay. Zero for now, which turns A* into a plain shortest-path search. */
    private static int estimate(Datasets held, Problem problem) {
        return 0;
    }

    private static Facts merged(Map<Address, Set<String>> merged) {
        return Facts.of(merged.entrySet().stream().map(e -> Clause.of(e.getKey(), e.getValue())).toList());
    }

    private static List<Found> path(Node node) {
        Deque<Found> steps = new ArrayDeque<>();
        for (Node n = node; n.via() != null; n = n.parent()) {
            steps.addFirst(new Found(n.via(), n.name(), n.with()));
        }
        return List.copyOf(steps);
    }

    /** What can ever be held, what is wanted beyond it, what no one ensures on the way, and what deploying would fix. */
    private static PlanResult noPlan(Problem problem, List<Action> usable) {
        // A generous estimate: every condition ever ensured on a schema counts as held together, on one dataset.
        // It may call reachable what isn't, never the other way, so what it calls unreachable truly is.
        Map<Address, Set<String>> merged = new HashMap<>();
        problem.have().values().forEach(c -> merged.computeIfAbsent(c.schema(), k -> new java.util.TreeSet<>())
                .addAll(c.conditions()));
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Action action : usable) {
                if (!merged(merged).satisfyAll(action.contract().required())) {
                    continue;
                }
                List<Clause> gives = new ArrayList<>(action.contract().ensured());
                action.contract().keeps().forEach((field, keep) ->
                        gives.add(action.contract().ensures().get(field).with(keep.conditions())));
                for (Clause c : gives) {
                    boolean newSchema = !merged.containsKey(c.schema());
                    boolean newConditions = merged.computeIfAbsent(c.schema(), k -> new java.util.TreeSet<>())
                            .addAll(c.conditions());
                    grew |= newSchema || newConditions;
                }
            }
        }
        Facts reachable = merged(merged);

        // Only clauses on the way to a want: work back from the wants through the actions that ensure them.
        List<Action> every = problem.deployable();
        Set<Clause> relevant = new HashSet<>(problem.want());
        Set<Action> leading = new HashSet<>();
        grew = true;
        while (grew) {
            grew = false;
            for (Action action : every) {
                Facts ensured = Facts.of(action.contract().ensured());
                if (!leading.contains(action) && relevant.stream().anyMatch(ensured::satisfy)) {
                    leading.add(action);
                    relevant.addAll(action.contract().required());
                    grew = true;
                }
            }
        }
        Set<Clause> missing = new HashSet<>();
        for (Clause clause : relevant) {
            boolean ensuredBySomeone = every.stream().anyMatch(a -> Facts.of(a.contract().ensured()).satisfy(clause));
            if (!reachable.satisfy(clause) && !ensuredBySomeone) {
                missing.add(clause);
            }
        }

        List<Address> wouldHelp = search(problem, every)
                .map(steps -> steps.stream().map(Found::action).filter(s -> !usable.contains(s)).distinct()
                        .map(Action::address).toList())
                .orElse(List.of());
        return new PlanResult.NoPlan(Set.copyOf(reachable.unsatisfied(problem.want())), missing, wouldHelp);
    }
}
