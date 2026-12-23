package dev.amorphic.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.catalogue.PlannedRecipes;
import dev.amorphic.composer.Recipe;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.Contract;
import dev.amorphic.planner.Demand;
import dev.amorphic.planner.Facts;
import dev.amorphic.planner.PlanRecipe;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import dev.amorphic.planner.Problem;
import dev.amorphic.planner.Replay;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the outcome should ask for and doesn't. The rules in {@code governor-rules.yaml} say which kind of mistake calls for
 * which want; the eval set says whether it happens. Once a person has approved a want, the recipe that serves is replayed
 * against it, and the planner looks for one that meets it. Where nothing in the catalogue can, what is missing is demanded: a
 * specification, worked out from the contracts, for someone to build.
 */
public final class Wants {

    /** Which recording of a ticket to answer from has no bearing on whether the answer is right. */
    private static final String RECORDING = "recording";

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());
    private static final JsonNodeFactory F = JsonNodeFactory.instance;

    private record Build(Address specification, Address request, String description, String owner) {}

    private record Rule(String name, Clause want, Set<String> given, int wrong, String why, Build demand) {}

    private record Asks(Map<String, Clause> have, Set<Clause> want) {}

    /** How far a want has come. */
    public enum State {
        /** The mistakes call for it, and nobody has approved it. */
        PROPOSED,
        /** The outcome asks for it, and no recipe can give it. */
        UNMET,
        /** Someone has been asked to build what is missing. */
        DEMANDED,
        /** Someone has built it. It is in the workshop, on its way to customers. */
        BUILT,
        /** The recipe that serves meets it. */
        MET
    }

    /** A ticket that went wrong the way a rule describes. */
    public record Mistake(String ticket, String slice, Ticket.Answer right, String decision, Integer clause) {}

    /**
     * @param mistakes what calls for it, in the recipe that serves now
     * @param recipe   the recipe that serves
     * @param missing  what nothing in the catalogue ensures, or empty before the planner was asked
     * @param demand   what is asked for, proposed or approved, or null
     * @param owner    who owns the rules it would follow
     */
    public record Want(String name, Clause clause, State state, String why, List<Mistake> mistakes, int cases, Address recipe,
            List<Clause> missing, Demand demand, String owner, Governor.Proposal proposal) {}

    /** What a demand adds to the workshop: the aspects of the capability, and of the version nobody has built. */
    record Asked(Map<String, JsonNode> capability, Map<String, JsonNode> version) {}

    private final FileCatalogue published;
    private final FileCatalogue workshop;
    private final Supplier<Recipe> serving;
    private final Evals evals;
    private final Set<Address> running;
    private final Models models;
    private final Address evalSet;
    private final List<Rule> rules;
    private final Asks asks;

    /** @param running what the app runs: a plan can use nothing else */
    Wants(Path env, FileCatalogue published, FileCatalogue workshop, Supplier<Recipe> serving, Evals evals, List<Address> running,
            Models models, Address evalSet) {
        this.published = published;
        this.workshop = workshop;
        this.serving = serving;
        this.evals = evals;
        this.running = Set.copyOf(running);
        this.models = models;
        this.evalSet = evalSet;
        this.rules = rules(read(env.resolve("governor-rules.yaml")));
        this.asks = asks(read(env.resolve("problems.yaml")));
    }

    private static JsonNode read(Path file) {
        try {
            return YAML.readTree(file.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
    }

    private static List<Rule> rules(JsonNode file) {
        List<Rule> out = new ArrayList<>();
        file.path("wants").forEach(r -> {
            JsonNode d = r.path("demand");
            Set<String> given = new LinkedHashSet<>();
            r.path("given").forEach(g -> given.add(g.asText()));
            out.add(new Rule(r.path("name").asText(), Clause.parse(r.path("want").asText()), given, r.path("wrong").asInt(),
                    r.path("why").asText(), new Build(Address.parse(d.path("specification").asText()),
                            Address.parse(d.path("request").asText()), d.path("description").asText(), d.path("owner").asText())));
        });
        return List.copyOf(out);
    }

    private static Asks asks(JsonNode file) {
        JsonNode p = file.path("problems").path(Support.OUTCOME.name());
        Map<String, Clause> have = new LinkedHashMap<>();
        p.path("have").properties().forEach(e -> have.put(e.getKey(), Clause.parse(e.getValue().asText())));
        Set<Clause> want = new LinkedHashSet<>();
        p.path("want").forEach(w -> want.add(Clause.parse(w.asText())));
        return new Asks(have, want);
    }

    /** Each want that the mistakes call for, or that the outcome already asks for, in the order of the rules. */
    public List<Want> look() {
        Recipe recipe = serving.get();
        Evals.Report report = evals.run();
        return rules.stream().flatMap(r -> look(r, recipe, report).stream()).toList();
    }

    private Optional<Want> look(Rule rule, Recipe recipe, Evals.Report report) {
        List<Mistake> mistakes = mistakes(rule, report);
        int cases = (int) report.results().stream().filter(r -> r.verdict() != Evals.Verdict.NOT_RECORDED).count();
        Set<Clause> wanted = wanted(recipe.address());
        if (!wanted.contains(rule.want())) {
            return mistakes.size() < rule.wrong() ? Optional.empty()
                    : Optional.of(new Want(rule.name(), rule.want(), State.PROPOSED, rule.why(), mistakes, cases, recipe.address(), List.of(),
                            null, rule.demand().owner(), new Governor.Proposal("want-" + rule.name(), Governor.Move.WANT, recipe.address(),
                                    "Ask more of every reply: it must be " + String.join(", ", rule.want().conditions()) + ".",
                                    List.of(evidence(rule, mistakes, cases)), null)));
        }
        CatalogueCopy catalogue = published.current();
        if (ensured(recipe, catalogue).satisfy(rule.want())) {
            return Optional.of(new Want(rule.name(), rule.want(), State.MET, rule.why(), mistakes, cases, recipe.address(), List.of(), null,
                    rule.demand().owner(), null));
        }
        Problem problem = problem(wanted, catalogue, List.of(), recipe.address());
        List<Clause> missing = Planner.plan(problem) instanceof PlanResult.NoPlan none ? none.missing().stream().sorted().toList() : List.of();
        if (!missing.contains(rule.want())) {
            // Something could ensure it: a recipe is what is missing, not a step.
            return Optional.of(new Want(rule.name(), rule.want(), State.UNMET, rule.why(), mistakes, cases, recipe.address(), missing, null,
                    rule.demand().owner(), null));
        }
        Build build = rule.demand();
        Demand demand = Demand.of(build.specification(), build.request(), rule.want(), problem).without(RECORDING);
        boolean asked = workshop.current().entries().stream().anyMatch(e -> e.address().equals(build.specification()));
        boolean built = workshop.current().catalogue().actions().stream().anyMatch(a -> !a.planned() && Built.same(a.address(), build.specification()));
        return Optional.of(new Want(rule.name(), rule.want(), built ? State.BUILT : asked ? State.DEMANDED : State.UNMET, rule.why(), mistakes, cases,
                recipe.address(), missing, demand, build.owner(), asked ? null
                        : new Governor.Proposal("build-" + build.specification().name(), Governor.Move.DEMAND, build.specification(),
                                "Ask for " + build.specification() + " to be built. " + build.description(),
                                List.of(recipe.address() + " doesn't ensure " + rule.want() + ", and neither does anything else in the"
                                        + " catalogue.", evidence(rule, mistakes, cases)), build.owner())));
    }

    /** What {@code recipe} ensures, by the contracts of its steps. */
    private Facts ensured(Recipe recipe, CatalogueCopy catalogue) {
        Replay replay = Replay.of(recipe, asks.have(), catalogue.catalogue().actions().stream().map(models::onTerms).toList());
        if (!replay.complete()) {
            Replay.Step stuck = replay.steps().get(replay.steps().size() - 1);
            throw new IllegalStateException("can't say what " + recipe.address() + " ensures: at " + stuck.name() + ", " + stuck.fault());
        }
        return replay.held().facts();
    }

    /** {@code more} is what a plan may use besides what is published. */
    private Problem problem(Set<Clause> wanted, CatalogueCopy catalogue, List<Action> more, Address outcome) {
        Set<Clause> want = new LinkedHashSet<>(asks.want());
        want.addAll(wanted);
        // Each step stays as it is served, unless what is added does the same: one step may be catalogued on more than one model.
        // Where none of them serves any more, the one published last stands for the step.
        Map<String, Address> serves = new LinkedHashMap<>();
        catalogue.catalogue().actions().stream().filter(a -> !a.isWithdrawn()).map(Action::address)
                .forEach(v -> serves.put(v.kind() + "/" + v.name(), v));
        models.versions(serving.get()).forEach(v -> serves.put(v.kind() + "/" + v.name(), v));
        more.forEach(a -> serves.put(a.address().kind() + "/" + a.address().name(), a.address()));
        List<Action> actions = Stream.concat(catalogue.catalogue().actions().stream(), more.stream())
                .filter(a -> a.address().equals(serves.getOrDefault(a.address().kind() + "/" + a.address().name(), a.address())))
                .map(models::onTerms).toList();
        Set<Address> available = actions.stream().map(Action::address).filter(running::contains).collect(Collectors.toSet());
        boolean person = aspect(outcome, "expectation").map(Expectation::read)
                .filter(e -> e.unhappy().contains(dev.amorphic.expectation.Action.HAND_TO_PERSON)).isPresent();
        return new Problem(Support.OUTCOME.name(), asks.have(), want, actions, available, catalogue.changeNumber(), List.of(Models.CALLS), List.of(),
                Set.of(), person);
    }

    /**
     * Whether {@code version}, in the workshop, can simply take the place of the step that serves: there is one, and it needs
     * nothing more than that does, what its model may be sent included. Where it can't, the planner is asked for a recipe.
     */
    boolean standsIn(Address version) {
        Optional<Action> now = models.versions(serving.get()).stream().filter(v -> Built.same(v, version)).findFirst()
                .flatMap(v -> action(published, v));
        return now.isPresent() && action(workshop, version).filter(a -> a.contract().substitutionFaults(now.get().contract()).isEmpty()).isPresent();
    }

    private Optional<Action> action(FileCatalogue in, Address version) {
        return in.current().catalogue().actions().stream().filter(a -> a.address().equals(version)).findFirst().map(models::onTerms);
    }

    /** A recipe that the planner made with a version still in the workshop, and what it was planned against. */
    record Planned(Recipe recipe, String catalogueChangeNumber) {}

    /**
     * Asks the planner for a recipe that gives everything the outcome asks for, with {@code version} to choose from besides what
     * is published. Nobody says where it goes: its contract does. Where something asked for can't be had yet, the recipe needn't
     * give it if the one that serves doesn't either: that is no reason to hold a version that has nothing to do with it.
     *
     * @return empty where the planner has no use for it: without it the ticket is answered with fewer calls to a model, or as few
     *     and fewer steps
     */
    Optional<Planned> recipeWith(Address version) {
        Recipe serves = serving.get();
        CatalogueCopy catalogue = published.current();
        List<Action> built = workshop.current().catalogue().actions().stream().filter(a -> a.address().equals(version)).toList();
        Set<Clause> all = wanted(serves.address());
        Facts now = ensured(serves, catalogue);
        for (Set<Clause> wanted : List.of(all, all.stream().filter(now::satisfy).collect(Collectors.toSet()))) {
            Problem problem = problem(wanted, catalogue, built, serves.address());
            if (Planner.plan(problem) instanceof PlanResult.Found found
                    && found.plan().steps().stream().anyMatch(a -> a.address().equals(version))) {
                return Optional.of(new Planned(PlanRecipe.of(next(serves.address()), serves.input(), serves.description(), problem,
                        found.plan()), catalogue.changeNumber()));
            }
        }
        return Optional.empty();
    }

    /** The outcome's next version. Withdrawn recipes keep their numbers, so it is after the highest in either catalogue. */
    Address next(Address outcome) {
        return Stream.of(published, workshop).map(c -> PlannedRecipes.next(outcome, c.current().catalogue()))
                .max((a, b) -> a.version().orElseThrow().compareTo(b.version().orElseThrow())).orElseThrow();
    }

    private Optional<JsonNode> body(Address outcome) {
        return aspect(outcome, "wants");
    }

    private Optional<JsonNode> aspect(Address outcome, String name) {
        return published.current().entries().stream().filter(e -> e.address().equals(outcome)).map(Entry::aspects)
                .filter(a -> a.containsKey(name)).map(a -> a.get(name).body()).findFirst();
    }

    private Set<Clause> wanted(Address outcome) {
        Set<Clause> out = new LinkedHashSet<>();
        body(outcome).ifPresent(b -> b.path("clauses").forEach(c -> out.add(Clause.parse(c.asText()))));
        return out;
    }

    private static List<Mistake> mistakes(Rule rule, Evals.Report report) {
        return report.results().stream().filter(r -> r.verdict() == Evals.Verdict.WRONG)
                .filter(r -> rule.given().contains(r.runs().get(0).decision())
                        && !r.right().decision().equals(r.runs().get(0).decision()))
                .map(r -> new Mistake(r.ticket(), r.slice(), r.right(), r.runs().get(0).decision(), r.runs().get(0).clause())).toList();
    }

    private String evidence(Rule rule, List<Mistake> mistakes, int cases) {
        return "On " + cases + " tickets of " + evalSet + ", " + mistakes.size() + " went wrong this way ("
                + mistakes.stream().map(Mistake::ticket).collect(Collectors.joining(", ")) + "). " + rule.why();
    }

    /** The outcome's wants with the one that proposal {@code id} adds. */
    Map<String, JsonNode> withWant(String id) {
        Want want = proposed(id);
        ObjectNode body = body(want.recipe()).map(b -> (ObjectNode) b.deepCopy()).orElseGet(F::objectNode);
        body.withArray("clauses").add(want.clause().toString());
        return Map.of("wants", body);
    }

    /** What proposal {@code id} asks somebody to build. */
    Asked asked(String id) {
        Want want = proposed(id);
        Demand demand = want.demand();
        String description = rules.stream().filter(r -> r.name().equals(want.name())).findFirst().orElseThrow().demand().description();
        Map<String, JsonNode> version = new LinkedHashMap<>();
        version.put("contract", contract(demand.contract()));
        version.put("lifecycle", F.objectNode().put("planned", "Nobody has built it yet."));
        version.put("visibility", F.objectNode().put("stage", "private").set("callers", F.arrayNode().add(want.owner())));
        ObjectNode why = F.objectNode().put("outcome", want.recipe().toString()).put("meets", demand.meets().toString());
        demand.after().ifPresent(a -> why.put("after", a.toString()));
        why.put("owner", want.owner()).put("evals", evalSet.toString());
        want.mistakes().forEach(m -> why.withArray("cases").add(m.ticket()));
        version.put("demand", why);
        return new Asked(Map.of("about", F.objectNode().put("kind", "capability").put("description", description)), version);
    }

    private static ObjectNode contract(Contract c) {
        ObjectNode out = F.objectNode().put("request", c.request().toString()).put("kind", c.kind().text());
        ObjectNode requires = out.putObject("requires");
        c.requires().forEach((field, clause) -> requires.put(field, clause.toString()));
        ObjectNode ensures = out.putObject("ensures");
        c.ensures().forEach((field, clause) -> ensures.put(field, clause.toString()));
        return out;
    }

    private Want proposed(String id) {
        return look().stream().filter(w -> w.proposal() != null && w.proposal().id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("nothing called " + id + " is proposed now"));
    }
}
