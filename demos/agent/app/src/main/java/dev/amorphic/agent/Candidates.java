package dev.amorphic.agent;

import dev.amorphic.addressing.Address;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Recipes;
import dev.amorphic.expectation.Comparison;
import dev.amorphic.expectation.EvalGate;
import dev.amorphic.expectation.EvalRun;
import dev.amorphic.expectation.EvalRunLog;
import dev.amorphic.expectation.Expectation;
import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * New versions of the pipeline's steps, waiting in the workshop. Each is put through the eval set in the published
 * recipe, in place of the step it would replace, so that nothing differs between the two runs but that step. The gate in
 * the outcome's expectation then says whether it is held. Every run is kept as evidence.
 */
public final class Candidates {

    /** Where a candidate stands. */
    public enum State {
        /** The gate holds it: it would leave customers worse off. */
        HELD,
        /** Nothing holds it so far, but not every ticket of the eval set has been answered by both. */
        WAITING,
        /** Every ticket is compared and nothing holds it: it may be tried beside what serves. */
        READY
    }

    /**
     * @param compared how many of the eval set's {@code cases} both have answered, the only ones compared
     * @param slices   what changed, for each slice with a ticket compared
     * @param wording  how the replies compare where both decided right
     * @param cost     what each costs, or null where nothing is compared
     */
    public record Judged(Address candidate, String instance, Address published, String publishedInstance, int cases,
            int compared, State state, EvalGate gate, List<EvalGate.Slice> slices, Wording wording, Cost cost) {}

    /** What one answer costs on average, in dollars, over the tickets both have answered. */
    public record Cost(double before, double after) {}

    /**
     * The wording of the replies to tickets both decided right. It is shown, and never holds: the judge is trusted only where
     * a person sees what it says (decision 33).
     *
     * @param replies how many replies are compared
     * @param same    how many are word for word the same, so there is nothing to judge
     * @param judged  how many of the others the judge has read both of
     * @param lost    the tickets whose reply was fit to send and now isn't, gained the other way round
     * @param trusted whether the judge meets its bar; if not, its verdicts count for nothing, and neither list has any
     */
    public record Wording(int replies, int same, int judged, List<String> lost, List<String> gained, boolean trusted) {

        /** @param found the tickets with each result, none of them decided differently */
        static Wording of(Map<Comparison.Result, List<String>> found, boolean trusted) {
            Function<Comparison.Result, List<String>> of = r -> found.getOrDefault(r, List.of());
            int replies = found.values().stream().mapToInt(List::size).sum();
            int same = of.apply(Comparison.Result.SAME).size();
            return new Wording(replies, same, replies - same - of.apply(Comparison.Result.NOT_JUDGED).size(),
                    trusted ? of.apply(Comparison.Result.LOST) : List.of(),
                    trusted ? of.apply(Comparison.Result.GAINED) : List.of(), trusted);
        }
    }

    /** An eval run, and the answers it was made from. */
    private record Tried(EvalRun run, Evals.Report report) {}

    private final Supplier<CatalogueCopy> published;
    private final Evals evals;
    /** The support pipeline run by a given recipe. */
    private final Function<Recipe, Support> pipelines;
    private final Function<Address, String> instances;
    private final Address evalSet;
    private final Judge judge;
    private final Models models;
    private final EvalRunLog log;
    private final Clock clock;

    /**
     * @param instances who answers for a step's address
     * @param evalSet   which eval set, pinned to a version
     */
    public Candidates(Supplier<CatalogueCopy> published, Evals evals, Function<Recipe, Support> pipelines,
            Function<Address, String> instances, Address evalSet, Judge judge, Models models, EvalRunLog log, Clock clock) {
        this.published = published;
        this.evals = evals;
        this.pipelines = pipelines;
        this.instances = instances;
        this.evalSet = evalSet;
        this.judge = judge;
        this.models = models;
        this.log = log;
        this.clock = clock;
    }

    /** The recipe that serves. */
    Recipe serving() {
        return Recipes.among(() -> published.get().catalogue().outcomes()).recipe(Support.OUTCOME, null).chosen()
                .orElseThrow(() -> new IllegalStateException("no recipe is published for " + Support.OUTCOME));
    }

    /** The step of {@code recipe} that {@code candidate} would replace. */
    static Recipe.Step step(Recipe recipe, Address candidate) {
        return find(recipe, candidate).orElseThrow(() -> new IllegalStateException(candidate + " isn't a step of " + recipe.address()));
    }

    /** That step, or none where the recipe has nothing that does what {@code candidate} does. */
    static Optional<Recipe.Step> find(Recipe recipe, Address candidate) {
        return recipe.steps().stream().filter(s -> Built.same(s.capability(), candidate)).findFirst();
    }

    Address evalSet() {
        return evalSet;
    }

    /** {@code candidate}, through the eval set, against the step it would replace. */
    public Judged judge(Address candidate) {
        Recipe recipe = serving();
        Recipe.Step step = step(recipe, candidate);
        Tried before = run(recipe, step.name());
        Tried now = run(with(recipe, step, candidate), step.name());
        log.keep(clock.instant(), before.run());
        log.keep(clock.instant(), now.run());
        return costed(judge(gate(recipe), before.run(), now.run(), evals.sizes(), wording(before.report(), now.report())), before, now);
    }

    /**
     * A recipe judged as a whole: it has a step that the one serving doesn't, or changes several.
     *
     * @param judged the recipe as a whole, against the one that serves
     * @param before the tickets where the recipe that serves promises what isn't due, and after the same of this one
     */
    public record Whole(Judged judged, List<String> before, List<String> after) {}

    /** The recipe that serves with each of {@code versions} in its step's place, as {@code address}. */
    Recipe with(List<Address> versions, Address address) {
        Recipe made = serving();
        for (Address version : versions) {
            made = with(made, step(made, version), version);
        }
        return new Recipe(address, made.input(), made.description(), made.steps(), null, made.visibility(), made.result());
    }

    /**
     * {@code made} through the eval set, as a whole: {@code candidate} adds a step to it, or it changes several, so there is no
     * one step to compare.
     *
     * @param instance what to call it
     */
    Whole judge(Address candidate, String instance, Recipe made) {
        Recipe recipe = serving();
        Tried before = whole(recipe, recipe.address().toString());
        Tried now = whole(made, instance);
        log.keep(clock.instant(), before.run());
        log.keep(clock.instant(), now.run());
        Judged j = costed(compare(gate(recipe), before.run(), now.run(), evals.sizes(), wording(before.report(), now.report())), before, now);
        return new Whole(new Judged(candidate, instance, recipe.address(), recipe.address().toString(), j.cases(),
                j.compared(), j.state(), j.gate(), j.slices(), j.wording(), j.cost()), wrongPromises(before.report()), wrongPromises(now.report()));
    }

    /** {@code ticket} answered with {@code candidate} in place of the step it would replace. No customer sees it. */
    Support.Answered answer(Address candidate, Ticket ticket, int run) {
        Recipe recipe = serving();
        Recipe.Step step = find(recipe, candidate).orElseThrow(() -> new IllegalArgumentException(
                "today's recipe has no step that " + candidate.name() + "@" + candidate.version().orElseThrow() + " could replace"));
        return pipelines.apply(with(recipe, step, candidate)).answer(ticket, run);
    }

    private Judged costed(Judged j, Tried before, Tried now) {
        Set<String> both = ids(before.run());
        both.retainAll(ids(now.run()));
        Function<Tried, Double> average = t -> models.average(t.report().results().stream().filter(r -> both.contains(r.ticket())));
        Double was = average.apply(before);
        Double is = average.apply(now);
        return new Judged(j.candidate(), j.instance(), j.published(), j.publishedInstance(), j.cases(), j.compared(), j.state(), j.gate(),
                j.slices(), j.wording(), was == null || is == null ? null : new Cost(was, is));
    }

    /** Whether {@code candidate} itself answers a step of {@code recipe}: one version may be made with more than one model. */
    boolean uses(Recipe recipe, Address candidate) {
        return models.versions(recipe).contains(candidate);
    }

    private static List<String> wrongPromises(Evals.Report report) {
        return report.results().stream().filter(r -> r.verdict() == Evals.Verdict.WRONG)
                .filter(r -> Built.PROMISES.contains(r.runs().get(0).decision())
                        && !r.right().decision().equals(r.runs().get(0).decision())).map(Evals.Result::ticket).toList();
    }

    /**
     * The eval set through all of {@code recipe}, as evidence about the recipe, made by the instances named beside it.
     *
     * @param name what the evidence calls a recipe with no plan: until it is tried, its number isn't its own
     */
    private Tried whole(Recipe recipe, String name) {
        // Run here for its evidence, whoever may have it.
        Evals.Report report = evals.run(pipelines.apply(new Recipe(recipe.address(), recipe.input(), recipe.description(), recipe.steps(),
                recipe.plan(), null, recipe.result())));
        return new Tried(new EvalRun(recipe.plan() != null ? recipe.plan().toString() : name, recipe.address(),
                recipe.steps().stream().map(s -> instances.apply(SupportSteps.chosen(s))).collect(Collectors.toSet()), evalSet,
                cases(report)), report);
    }

    /** Judges {@code now} against {@code before} over the tickets both have answered; {@code sizes} is how many each slice has. */
    static Judged judge(EvalGate gate, EvalRun before, EvalRun now, Map<String, Integer> sizes, Wording wording) {
        if (!before.beside().equals(now.beside())) {
            throw new IllegalArgumentException(now.instance() + " and " + before.instance()
                    + " were run beside different steps, so a difference can't be put down to either");
        }
        return compare(gate, before, now, sizes, wording);
    }

    private static Judged compare(EvalGate gate, EvalRun before, EvalRun now, Map<String, Integer> sizes, Wording wording) {
        Set<String> both = ids(before);
        both.retainAll(ids(now));
        EvalRun was = before.only(both);
        // A slice with nothing compared yet can't have lost anyone; until it has, the candidate waits.
        Set<String> present = was.cases().stream().map(EvalRun.Case::slice).collect(Collectors.toSet());
        List<EvalGate.Slice> slices = new EvalGate(gate.chance(), gate.noneLost().stream().filter(present::contains)
                .collect(Collectors.toSet())).judge(was, now.only(both), sizes).slices();
        int cases = sizes.values().stream().mapToInt(Integer::intValue).sum();
        State state = slices.stream().anyMatch(s -> s.held() != EvalGate.Held.NOT_HELD) ? State.HELD
                : both.size() < cases ? State.WAITING : State.READY;
        return new Judged(now.realises(), now.instance(), before.realises(), before.instance(), cases, both.size(), state,
                gate, slices, wording, null);
    }

    private Wording wording(Evals.Report before, Evals.Report now) {
        Map<String, Evals.Result> after = now.results().stream().collect(Collectors.toMap(Evals.Result::ticket, r -> r));
        Map<Comparison.Result, List<String>> found = new EnumMap<>(Comparison.Result.class);
        for (Evals.Result was : before.results()) {
            Evals.Result is = after.get(was.ticket());
            if (was.verdict() != Evals.Verdict.RIGHT || is.verdict() != Evals.Verdict.RIGHT) {
                continue;
            }
            Ticket ticket = evals.ticket(was.ticket());
            for (int i = 0; i < was.runs().size(); i++) {
                int run = i + 1;
                found.computeIfAbsent(judge.comparison().compare(was.runs().get(i).given(), is.runs().get(i).given(),
                        reply -> judge.verdict(ticket, run, reply).map(Judge.Verdict::fit)), r -> new ArrayList<>())
                        .add(ticket.runs() == 1 ? ticket.id() : ticket.id() + ", run " + run);
            }
        }
        return Wording.of(found, judge.trusted());
    }

    private static Set<String> ids(EvalRun run) {
        return run.cases().stream().map(EvalRun.Case::id).collect(Collectors.toSet());
    }

    /** What is expected of {@code recipe}'s outcome. */
    Expectation expectation(Recipe recipe) {
        return published.get().entries().stream().filter(e -> e.address().equals(recipe.address()))
                .filter(e -> e.aspects().containsKey("expectation"))
                .map(e -> Expectation.read(e.aspects().get("expectation").body()))
                .findFirst().orElseThrow(() -> new IllegalStateException(recipe.address() + " has no expectation"));
    }

    private EvalGate gate(Recipe recipe) {
        EvalGate gate = expectation(recipe).evals();
        if (gate == null) {
            throw new IllegalStateException("the expectation of " + recipe.address() + " has no evals gate");
        }
        return gate;
    }

    private static Recipe with(Recipe recipe, Recipe.Step replaced, Address candidate) {
        return new Recipe(recipe.address(), recipe.input(), recipe.description(), recipe.steps().stream()
                .map(s -> s != replaced ? s
                        : new Recipe.Step(s.name(), candidate, s.schema(), s.each(), s.passThrough(), s.with())).toList(),
                null, recipe.visibility(), recipe.result());
    }

    /** The eval set through {@code recipe}, as evidence about whoever answers {@code step}: the tickets recorded so far. */
    private Tried run(Recipe recipe, String step) {
        Address address = SupportSteps.chosen(recipe.step(step));
        Set<String> beside = recipe.steps().stream().filter(s -> !s.name().equals(step))
                .map(s -> instances.apply(SupportSteps.chosen(s))).collect(Collectors.toSet());
        Evals.Report report = evals.run(pipelines.apply(recipe));
        return new Tried(new EvalRun(instances.apply(address), address, beside, evalSet, cases(report)), report);
    }

    private static List<EvalRun.Case> cases(Evals.Report report) {
        return report.results().stream().filter(r -> r.verdict() != Evals.Verdict.NOT_RECORDED)
                .map(r -> new EvalRun.Case(r.ticket(), r.slice(), EvalRun.Result.valueOf(r.verdict().name()))).toList();
    }
}
