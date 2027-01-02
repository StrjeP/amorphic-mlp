package dev.amorphic.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.catalogue.Lookup;
import dev.amorphic.catalogue.PlannedRecipes;
import dev.amorphic.composer.Recipe;
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.Planning;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.PlanRecipe;
import dev.amorphic.planner.PlanResult;
import java.nio.file.Path;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /planner/plans/{problem}}: plans for a problem from {@code problems.yaml}, over what the catalogue holds
 * and the inventory says is running, and adds the recipe the plan becomes to the workshop, private to the planner
 * (spec 05, pass 6). Planning the same thing again finds the same plan, and adds nothing.
 */
@RestController
class PlannerController {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Inventory inventory;
    private final CatalogueCache catalogue;
    private final FileCatalogue workshop;
    private final Problems problems;

    PlannerController(Inventory inventory, CatalogueCache catalogue,
            @Qualifier("workshopCatalogue") FileCatalogue workshop, @Value("${amorphic.problems}") String problems) {
        this.inventory = inventory;
        this.catalogue = catalogue;
        this.workshop = workshop;
        this.problems = new Problems(Path.of(problems));
    }

    @PostMapping(path = "/planner/plans/{name}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> plan(@PathVariable String name) throws Exception {
        var found = problems.find(name);
        if (found.isEmpty()) {
            return ResponseEntity.status(404).body(JSON.createObjectNode().put("error", "no problem called " + name
                    + " in problems.yaml; there are " + problems.names()).toString());
        }
        Problems.Problem p = found.get();
        Planning.Answer answer = Planning.plan(name, inventory, () -> CatalogueView.of(catalogue), p.have(), p.want(),
                InventoryController.TIMEOUT);
        ObjectNode body = JSON.createObjectNode().put("problem", name);
        if (answer instanceof Planning.Unobserved u) {
            return ResponseEntity.status(503).body(body.put("error", u.reason()).toString());
        }
        Planning.Planned planned = (Planning.Planned) answer;
        var problem = planned.problem();
        body.put("catalogue", problem.catalogueChangeNumber());
        var have = body.putObject("have");
        p.have().forEach((field, clause) -> have.put(field, clause.toString()));
        var want = body.putArray("want");
        new TreeSet<>(p.want()).forEach(c -> want.add(c.toString()));
        var available = body.putArray("available");
        problem.available().stream().map(Address::toString).sorted().forEach(available::add);

        switch (planned.result()) {
            case PlanResult.NoPlan none -> {
                var n = body.putObject("noPlan");
                var unreachable = n.putArray("unreachable");
                none.unreachable().stream().map(Clause::toString).sorted().forEach(unreachable::add);
                var missing = n.putArray("missing");
                none.missing().stream().map(Clause::toString).sorted().forEach(missing::add);
                var help = n.putArray("wouldHelp");
                none.wouldHelp().forEach(a -> help.add(a.toString()));
                var deprecated = n.putArray("deprecated");
                none.deprecated().forEach(a -> deprecated.add(a.toString()));
            }
            case PlanResult.Found f -> {
                var plan = body.putObject("plan");
                plan.put("address", f.plan().address().toString());
                var steps = plan.putArray("steps");
                f.plan().steps().forEach(a -> steps.add(a.address().toString()));
                // Every outcome the planner can see, in either catalogue: to find a recipe for this plan already
                // held, and the next version.
                var seen = catalogue.lookup(Lookup.of(p.outcome(), PlanRecipe.PLANNER, Visibility.Use.SERVE)).entries();
                switch (PlannedRecipes.add(workshop, seen, p.outcome(), p.input(), p.description(), problem, f.plan())) {
                    case PlannedRecipes.Added a -> recipe(body, a.recipe(), true).put("workshop", a.changeNumber());
                    case PlannedRecipes.AlreadyHeld h -> recipe(body, h.recipe(), false);
                    case PlannedRecipes.Refused r -> body.put("refused", r.reason());
                }
            }
        }
        return ResponseEntity.ok(body.toString());
    }

    private static ObjectNode recipe(ObjectNode body, Recipe r, boolean added) {
        ObjectNode o = body.putObject("recipe").put("address", r.address().toString()).put("added", added);
        o.put("visibility", r.visibility() == null ? "everyone" : r.visibility().toString());
        var steps = o.putArray("steps");
        for (Recipe.Step s : r.steps()) {
            ObjectNode step = steps.addObject().put("name", s.name()).put("capability", s.capability().toString());
            if (s.planned() != null) {
                step.put("planned", s.planned().toString());
            }
            var with = step.putObject("with");
            s.with().forEach(with::put);
        }
        return o;
    }
}
