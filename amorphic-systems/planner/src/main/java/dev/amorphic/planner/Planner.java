package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import java.util.ArrayDeque;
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

    private record Node(Facts held, Node parent, Action via, int cost, int priority, long order) {}

    public static PlanResult plan(Problem problem) {
        List<Action> usable = problem.usable();
        Optional<List<Action>> steps = search(problem, usable);
        if (steps.isPresent()) {
            return new PlanResult.Found(new Plan(steps.get(), problem.catalogueVersion()));
        }
        return noPlan(problem, usable);
    }

    private static Optional<List<Action>> search(Problem problem, List<Action> actions) {
        Facts start = Facts.of(problem.have().values());
        PriorityQueue<Node> frontier = new PriorityQueue<>(
                Comparator.comparingInt(Node::priority).thenComparingLong(Node::order));
        Map<Facts, Integer> cheapest = new HashMap<>();
        long order = 0;
        frontier.add(new Node(start, null, null, 0, estimate(start, problem), order++));
        cheapest.put(start, 0);

        while (!frontier.isEmpty()) {
            Node node = frontier.poll();
            if (node.cost() > cheapest.get(node.held())) {
                continue; // reached this state more cheaply since
            }
            if (node.held().satisfyAll(problem.want())) {
                return Optional.of(path(node));
            }
            for (Action action : actions) {
                if (!action.canRun(node.held()) || node.held().all().containsAll(action.contract().ensured())) {
                    continue; // can't run yet, or would ensure nothing new
                }
                Facts next = node.held().with(action.contract().ensured());
                int cost = node.cost() + stepCost(action);
                Integer known = cheapest.get(next);
                if (known != null && known <= cost) {
                    continue;
                }
                cheapest.put(next, cost);
                frontier.add(new Node(next, node, action, cost, cost + estimate(next, problem), order++));
            }
        }
        return Optional.empty();
    }

    private static int stepCost(Action action) {
        return 1;
    }

    /** A lower bound on the cost still to pay. Zero for now, which turns A* into a plain shortest-path search. */
    private static int estimate(Facts held, Problem problem) {
        return 0;
    }

    private static List<Action> path(Node node) {
        Deque<Action> steps = new ArrayDeque<>();
        for (Node n = node; n.via() != null; n = n.parent()) {
            steps.addFirst(n.via());
        }
        return List.copyOf(steps);
    }

    /** What can ever be held, what is wanted beyond it, what no one ensures on the way, and what deploying would fix. */
    private static PlanResult noPlan(Problem problem, List<Action> usable) {
        Facts reachable = Facts.of(problem.have().values());
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Action action : usable) {
                if (action.canRun(reachable) && !reachable.all().containsAll(action.contract().ensured())) {
                    reachable = reachable.with(action.contract().ensured());
                    grew = true;
                }
            }
        }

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
                .map(steps -> steps.stream().filter(s -> !usable.contains(s)).map(Action::address).toList())
                .orElse(List.of());
        return new PlanResult.NoPlan(Set.copyOf(reachable.unsatisfied(problem.want())), missing, wouldHelp);
    }
}
