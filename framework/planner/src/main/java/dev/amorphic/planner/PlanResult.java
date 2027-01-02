package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import java.util.List;
import java.util.Set;

/** What the planner answers: a plan, or the reason there is none. */
public sealed interface PlanResult {

    record Found(Plan plan) implements PlanResult {}

    /**
     * No plan from what is available.
     * <ul>
     *   <li>{@code unreachable}: wants that no sequence of available versions ensures.</li>
     *   <li>{@code missing}: clauses on the way to them that nothing ensures and you don't have; usually the
     *       thing to go and get. Empty when actions only wait on each other in a loop.</li>
     *   <li>{@code wouldHelp}: catalogued versions, not running now, that would make a plan if deployed.
     *       Empty when deploying wouldn't be enough.</li>
     *   <li>{@code deprecated}: versions that would make a plan, and were left out because what they were built for is
     *       deprecated. Empty when deploying something else would do.</li>
     * </ul>
     */
    record NoPlan(Set<Clause> unreachable, Set<Clause> missing, List<Address> wouldHelp,
            List<Address> deprecated) implements PlanResult {
        public NoPlan {
            unreachable = Set.copyOf(unreachable);
            missing = Set.copyOf(missing);
            wouldHelp = List.copyOf(wouldHelp);
            deprecated = List.copyOf(deprecated);
        }
    }
}
