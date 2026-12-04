package dev.amorphic.planner;

import java.util.ArrayList;
import java.util.List;

/** Pinned action versions in the order they run, and the catalogue they were chosen from. */
public record Plan(List<Action> steps, String catalogueVersion) {

    public Plan {
        steps = List.copyOf(steps);
    }

    public List<String> addresses() {
        return steps.stream().map(Action::toString).toList();
    }

    /**
     * Checks the plan against the problem, whoever made it: each step is a version the planner may use,
     * each step's requires hold when it runs, and at the end every want holds. No faults means the plan works.
     */
    public List<String> faults(Problem problem) {
        List<String> faults = new ArrayList<>();
        List<Action> usable = problem.usable();
        Facts held = Facts.of(problem.have().values());
        for (int i = 0; i < steps.size(); i++) {
            Action step = steps.get(i);
            String at = "step " + (i + 1) + ", " + step + ", ";
            if (!usable.contains(step)) {
                faults.add(at + "is not a version the planner may use (not catalogued, withdrawn, planned,"
                        + " not available, or not the highest of its major)");
                continue;
            }
            List<Clause> lacking = held.unsatisfied(step.contract().required());
            if (!lacking.isEmpty()) {
                faults.add(at + "requires " + Facts.text(lacking) + ", which nothing earlier ensures");
            }
            held = held.with(step.contract().ensured());
        }
        List<Clause> notReached = held.unsatisfied(problem.want());
        if (!notReached.isEmpty()) {
            faults.add("the plan ends without " + Facts.text(notReached));
        }
        return faults;
    }
}
