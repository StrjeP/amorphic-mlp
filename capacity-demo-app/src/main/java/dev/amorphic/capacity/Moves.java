package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Recipes;
import dev.amorphic.composer.Run;
import dev.amorphic.delivery.Retention.Allows;
import dev.amorphic.delivery.Storage;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.PlanRecipe;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import dev.amorphic.planner.Problem;
import dev.amorphic.topology.TopologyLog;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Making room by moving what must be kept and needn't be quick to read. Nothing is lost by it: the data is found by the
 * same name as before, and it can be moved back. The order of a move's steps is planned from their contracts, and the
 * composer runs the plan once for each item.
 */
final class Moves {

    private static final Address OUTCOME = Address.parse("pkg:outcome/move-item@1.0");
    private static final Address INPUT = Address.parse("pkg:schema/move@1.0");

    private final Holdings holdings;
    private final Store store;
    private final Governor governor;
    private final Supplier<CatalogueCopy> catalogue;
    private final Composer composer;

    Moves(Holdings holdings, Store store, Governor governor, Supplier<CatalogueCopy> catalogue, MoveSteps steps,
            Instance self, Executor background, TopologyLog topologies) {
        this.holdings = holdings;
        this.store = store;
        this.governor = governor;
        this.catalogue = catalogue;
        this.composer = new Composer(Recipes.among(() -> List.of(recipe())), steps, background, topologies,
                InstanceRef.of(self), Clock.systemUTC());
    }

    /** The move as the planner orders it: from an item and a place to go, to an item that has moved. */
    Recipe recipe() {
        CatalogueCopy now = catalogue.get();
        List<Action> actions = now.catalogue().actions();
        Problem problem = new Problem(OUTCOME.name(),
                Map.of("item", Clause.parse("pkg:schema/item@1.0"), "to", Clause.parse("pkg:schema/place@1.0"),
                        "approval", Clause.parse("pkg:schema/approval@1.0")),
                Set.of(Clause.parse("pkg:schema/item-moved@1.0")), actions,
                actions.stream().map(Action::address).collect(Collectors.toSet()), now.changeNumber());
        if (!(Planner.plan(problem) instanceof PlanResult.Found found)) {
            throw new IllegalStateException("the planner finds no safe way to move an item");
        }
        return PlanRecipe.of(OUTCOME, INPUT, "Moves one item of data to another place.", problem, found.plan());
    }

    /** What would be proposed for one kind of data: to move what may move to slower storage, if it fits there. */
    Optional<Proposals.Proposal> proposal(Holdings.Kind kind, LocalDate night, Proposals.Fixed fixed) {
        Address dataset = Address.parse(kind.dataset());
        List<Disk.Item> old = holdings.allowed(dataset, night, Allows.MOVE);
        if (old.isEmpty()) {
            return Optional.empty();
        }
        String id = "move-" + dataset.name() + "-to-" + old.get(old.size() - 1).name();
        List<Disk.Item> items = fixed.among(id, old);
        long bytes = items.stream().mapToLong(Disk.Item::bytes).sum();
        if (items.isEmpty() || bytes > store.slower().usage().free()) {
            return Optional.empty();
        }
        Storage to = store.slowerStorage();
        return Optional.of(new Proposals.Proposal(id, Proposals.MOVE, kind.dataset(), Proposals.IN_CHARGE,
                items.stream().map(Disk.Item::name).toList(), bytes, List.of(), List.of(),
                null,
                new Proposals.To(Store.SLOWER.toString(), to.delay().toMillis(), to.monthly(bytes), to.currency()), null,
                Proposals.undated(items)));
    }

    /**
     * Moves each of {@code items} to {@code to}, one at a time, and stops at the first that can't be moved: those before
     * it have moved, and it and those after it are where they were.
     *
     * @return what stopped it, or null if all of them moved
     */
    String move(Address dataset, List<String> items, Address to, String proposal, String by) {
        for (String item : items) {
            long used = store.disk().usage().used();
            ObjectNode request = Envelope.body().put("item", dataset.with("id", item).toString())
                    .put("to", to.toString());
            request.putObject("approval").put("proposal", proposal).put("by", by);
            Run run = composer.run(OUTCOME, Envelope.request(new Aspect(INPUT, request)), PlanRecipe.PLANNER);
            long made = used - store.disk().usage().used();
            if (made != 0) {
                governor.roomMade(made);
            }
            if (run.failed()) {
                return "step '" + run.failure().step() + "' for " + item + ": " + run.failure().reason();
            }
        }
        return null;
    }
}
