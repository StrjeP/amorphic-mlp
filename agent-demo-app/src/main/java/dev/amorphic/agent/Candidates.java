package dev.amorphic.agent;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.composer.Recipe;
import dev.amorphic.expectation.EvalGate;
import dev.amorphic.expectation.EvalRun;
import dev.amorphic.expectation.EvalRunLog;
import dev.amorphic.expectation.Expectation;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
     */
    public record Judged(Address candidate, String instance, Address published, String publishedInstance, int cases,
            int compared, State state, EvalGate gate, List<EvalGate.Slice> slices) {}

    private final CatalogueCopy published;
    private final CatalogueCopy workshop;
    private final Evals evals;
    /** The support pipeline run by a given recipe. */
    private final Function<Recipe, Support> pipelines;
    private final Function<Address, String> instances;
    private final Address evalSet;
    private final EvalRunLog log;
    private final Clock clock;

    /**
     * @param instances who answers for a step's address
     * @param evalSet   which eval set, pinned to a version
     */
    public Candidates(CatalogueCopy published, CatalogueCopy workshop, Evals evals, Function<Recipe, Support> pipelines,
            Function<Address, String> instances, Address evalSet, EvalRunLog log, Clock clock) {
        this.published = published;
        this.workshop = workshop;
        this.evals = evals;
        this.pipelines = pipelines;
        this.instances = instances;
        this.evalSet = evalSet;
        this.log = log;
        this.clock = clock;
    }

    /** Every version in the workshop, judged, in the order they were added. */
    public List<Judged> judge() {
        return workshop.catalogue().capabilities().values().stream()
                .flatMap(c -> c.versions() == null ? Stream.empty() : c.versions().stream())
                .map(Catalogue.Version::address).map(this::judge).toList();
    }

    private Judged judge(Address candidate) {
        Recipe recipe = published.catalogue().outcomes().stream().filter(r -> Support.OUTCOME.matches(r.address()))
                .findFirst().orElseThrow(() -> new IllegalStateException("no recipe is published for " + Support.OUTCOME));
        Recipe.Step step = recipe.steps().stream()
                .filter(s -> s.capability().kind().equals(candidate.kind()) && s.capability().name().equals(candidate.name()))
                .findFirst().orElseThrow(() -> new IllegalStateException(candidate + " isn't a step of " + recipe.address()));
        EvalRun before = run(recipe, step.name());
        EvalRun now = run(with(recipe, step, candidate), step.name());
        keep(before);
        keep(now);
        return judge(gate(recipe.address()), before, now, evals.sizes());
    }

    /** Judges {@code now} against {@code before} over the tickets both have answered; {@code sizes} is how many each slice has. */
    static Judged judge(EvalGate gate, EvalRun before, EvalRun now, Map<String, Integer> sizes) {
        if (!before.beside().equals(now.beside())) {
            throw new IllegalArgumentException(now.instance() + " and " + before.instance()
                    + " were run beside different steps, so a difference can't be put down to either");
        }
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
                gate, slices);
    }

    private static Set<String> ids(EvalRun run) {
        return run.cases().stream().map(EvalRun.Case::id).collect(Collectors.toSet());
    }

    private EvalGate gate(Address recipe) {
        return published.entries().stream().filter(e -> e.address().equals(recipe))
                .filter(e -> e.aspects().containsKey("expectation"))
                .map(e -> Expectation.read(e.aspects().get("expectation").body()).evals()).filter(g -> g != null)
                .findFirst().orElseThrow(() -> new IllegalStateException("the expectation of " + recipe + " has no evals gate"));
    }

    private static Recipe with(Recipe recipe, Recipe.Step replaced, Address candidate) {
        return new Recipe(recipe.address(), recipe.input(), recipe.description(), recipe.steps().stream()
                .map(s -> s != replaced ? s
                        : new Recipe.Step(s.name(), candidate, s.schema(), s.each(), s.passThrough(), s.with())).toList());
    }

    /** The eval set through {@code recipe}, as evidence about whoever answers {@code step}: the tickets recorded so far. */
    private EvalRun run(Recipe recipe, String step) {
        Address address = recipe.step(step).capability();
        Set<String> beside = recipe.steps().stream().filter(s -> !s.name().equals(step))
                .map(s -> instances.apply(s.capability())).collect(Collectors.toSet());
        List<EvalRun.Case> cases = evals.run(pipelines.apply(recipe)).results().stream()
                .filter(r -> r.verdict() != Evals.Verdict.NOT_RECORDED)
                .map(r -> new EvalRun.Case(r.ticket(), r.slice(), EvalRun.Result.valueOf(r.verdict().name()))).toList();
        return new EvalRun(instances.apply(address), address, beside, evalSet, cases);
    }

    /** Keeps the run as evidence, unless the last one of the instance said the very same. */
    private void keep(EvalRun run) {
        if (!run.cases().isEmpty() && log.latest(run.instance()).filter(e -> e.run().equals(run)).isEmpty()) {
            log.append(clock.instant(), run);
        }
    }

    public List<EvalRunLog.Entry> evidence() {
        return log.entries();
    }
}
