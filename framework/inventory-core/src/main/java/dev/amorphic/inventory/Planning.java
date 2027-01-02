package dev.amorphic.inventory;

import dev.amorphic.planner.Clause;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import dev.amorphic.planner.Problem;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

/**
 * Plans from the system as it is: the catalogue says which actions exist and what each promises (their contracts),
 * the inventory says which versions are running, and what each was shown to do. The problem names the catalogue change number it was made from.
 */
public final class Planning {

    private Planning() {}

    /** A plan, or the reason there is none, or that the inventory couldn't observe the system. */
    public sealed interface Answer permits Planned, Unobserved {}

    /** The planner's answer, with the problem it was given (what was catalogued and running at the time). */
    public record Planned(Problem problem, PlanResult result) implements Answer {}

    public record Unobserved(String reason) implements Answer {}

    /**
     * The planning problem called {@code name} (what the plan is for), for {@code have} and {@code want}, from one
     * catalogue copy and one observation.
     */
    public static Problem problem(String name, CatalogueView catalogue, InventorySnapshot observed,
            Map<String, Clause> have, Set<Clause> want) {
        return new Problem(name, have, want, catalogue.catalogue().actions(observed.met()), observed.available(), changeNumber(catalogue));
    }

    /** Observes the system now, then plans over what is running. */
    public static Answer plan(String name, Inventory inventory, Sources.Catalogues catalogue,
            Map<String, Clause> have, Set<Clause> want, Duration timeout) {
        CatalogueView view;
        try {
            view = catalogue.current();
        } catch (Exception e) {
            return new Unobserved("cannot read the catalogue: " + e.getMessage());
        }
        return switch (inventory.observe(timeout)) {
            case Inventory.Unavailable u -> new Unobserved(u.reason());
            case Inventory.Observed o -> {
                Problem problem = problem(name, view, o.snapshot(), have, want);
                yield new Planned(problem, Planner.plan(problem));
            }
        };
    }

    /** The copy's change number, as the reader has it; "unknown" for a reader that only has the content. */
    static String changeNumber(CatalogueView view) {
        return view.state() != null && view.state().changeNumber() != null ? view.state().changeNumber() : "unknown";
    }
}
