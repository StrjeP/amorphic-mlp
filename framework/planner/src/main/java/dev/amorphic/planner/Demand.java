package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A specification of something that doesn't exist: what a step would have to do for a problem to have a plan, worked out
 * when the planner finds a clause that nothing ensures ({@link PlanResult.NoPlan#missing}).
 *
 * <p>Only a missing <em>condition</em> can be demanded: the data can be made, and nothing says the condition holds of
 * it. What is asked for is then a check on that data, sitting right after the step that makes it. The check is sent the
 * data and everything that step was sent, since whoever made it needed no more to make it. It may turn out to
 * require less: a version may always require less than its specification.
 *
 * @param specification the address it would have, at a version, with no implementation named
 * @param meets         the clause that nothing ensures
 * @param after         the action whose data it would check, or empty when that data is in the input
 * @param contract      what it must require and ensure
 */
public record Demand(Address specification, Clause meets, Optional<Address> after, Contract contract) {

    /**
     * The demand for {@code missing}.
     *
     * @param request the schema the check will be sent
     * @throws IllegalArgumentException if a check wouldn't do: the data itself can't be made, or {@code missing} names
     *                                  no condition
     */
    public static Demand of(Address specification, Address request, Clause missing, Problem problem) {
        if (missing.conditions().isEmpty()) {
            throw new IllegalArgumentException("nothing makes " + missing + ", and a check only finds something out about"
                    + " data that can be made");
        }
        Clause bare = Clause.of(missing.schema());
        Problem without = new Problem(problem.name(), problem.have(), Set.of(bare), problem.catalogued(),
                problem.available(), problem.catalogueChangeNumber(), problem.weigh(), problem.passed(), problem.inProcess(),
                problem.stopsHandled());
        if (!(Planner.plan(without) instanceof PlanResult.Found found)) {
            throw new IllegalArgumentException("nothing makes " + bare + " either, so a check for "
                    + String.join(", ", missing.conditions()) + " would have nothing to check");
        }
        Plan plan = found.plan();
        List<String> names = plan.names();
        String made = plan.held().candidates(bare).get(0);
        int at = -1;
        for (int i = 0; i < names.size(); i++) {
            if (made.equals(names.get(i)) || made.startsWith(names.get(i) + ".")) {
                at = i;
            }
        }
        Map<String, Clause> requires = new LinkedHashMap<>();
        if (at >= 0) {
            requires.putAll(plan.steps().get(at).contract().requires());
        }
        String field = missing.schema().name();
        if (requires.putIfAbsent(field, bare) != null) {
            throw new IllegalArgumentException(names.get(at) + " is itself sent a field called " + field
                    + ", so the two can't be told apart");
        }
        return new Demand(specification, missing, at < 0 ? Optional.empty() : Optional.of(plan.steps().get(at).address()),
                new Contract(request, requires, Map.of(field, missing), Contract.Kind.CHECK, Map.of()));
    }

    /** The same, not sent {@code field}: something the step before needs that has no bearing on the check. */
    public Demand without(String field) {
        if (contract.ensures().containsKey(field)) {
            throw new IllegalArgumentException(field + " is what is checked");
        }
        Map<String, Clause> requires = new LinkedHashMap<>(contract.requires());
        requires.remove(field);
        return new Demand(specification, meets, after,
                new Contract(contract.request(), requires, contract.ensures(), contract.kind(), contract.keeps()));
    }
}
