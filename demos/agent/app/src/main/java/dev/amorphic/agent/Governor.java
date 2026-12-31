package dev.amorphic.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
import dev.amorphic.approval.Decisions;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.catalogue.PlannedRecipes;
import dev.amorphic.composer.Recipe;
import dev.amorphic.expectation.EvalGate;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.planner.Contract;
import dev.amorphic.planner.Permission;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the governor says of each version in the workshop, and the next move it proposes. A version that passes the gate on
 * the eval set is proposed for a trial beside what serves; one that then does as well on live tickets is proposed for
 * publishing; one on trial that turns out worse, for stopping. It also proposes what the outcome should ask for that it
 * doesn't, and a step to meet it where there is none ({@link Wants}). Nothing moves until a person approves, and each approval is
 * recorded with the evidence it rested on.
 *
 * <p>What it looks for and what its moves do are the demo's own. Who may approve, and the record, are the framework's
 * ({@link Approvals}): each decision is written as {@code pkg:schema/decision@1.0} and read back as this demo's
 * {@link Decision}. Lines written before that are read as they were.
 */
public final class Governor {

    /** The name it writes to the catalogues under. */
    static final String NAME = "governor";

    /** How far a version has come. */
    public enum Stage { PRIVATE, ON_TRIAL, PUBLISHED, WITHDRAWN }

    public enum Move { TRY, PUBLISH, STOP, WANT, DEMAND, PERMIT }

    /**
     * @param candidate the version it is about; for a want, the outcome; for versions judged together, the recipe with them
     * @param evidence  what it rests on, in words, naming the instances and tickets
     * @param owner     who must approve it, or null when it needs no one in particular
     */
    public record Proposal(String id, Move move, Address candidate, String what, List<String> evidence, String owner) {

        Proposal ownedBy(String owner) {
            return new Proposal(id, move, candidate, what, evidence, owner);
        }
    }

    /**
     * @param candidate the version, or for versions judged together the recipe with them in it
     * @param judged   how it does on the eval set, or null once it is published or withdrawn
     * @param trial    how it does on live tickets, or null unless it is on trial
     * @param reasons  why it stands where it does, in words, what holds it first
     * @param proposal the next move, or null when there is none to make yet
     * @param proof    for a check, how it does when tested on its own, or null
     * @param added    for a version that can't simply take a step's place, the recipe that the planner put it in, or null
     * @param needs    the permission that the next move waits for, or null
     * @param together the versions judged as one change, or null for one alone
     */
    public record Finding(Address candidate, Stage stage, Candidates.Judged judged, Live.Trial trial, List<String> reasons,
            Proposal proposal, Built.Proof proof, Added added, Needs needs, Together together) {}

    /** @param use what nobody has signed for, for any of {@code models} */
    public record Needs(List<Address> models, Permission.Use use) {

        String words() {
            return "nobody has signed for customers' tickets to go to " + models.stream().map(Address::name).collect(Collectors.joining(" or "))
                    + (use == Permission.Use.SERVE ? " to answer customers" : ", not even in a trial");
        }
    }

    /**
     * @param steps  the recipe's steps, in order
     * @param extra  those that the recipe that serves doesn't have, besides the version itself
     * @param left   those of the recipe that serves that this one does without
     * @param terms  what its models may be sent, in place of what, where somebody has said
     * @param before the tickets where the recipe that serves promises what isn't due, and after the same of this one
     */
    public record Added(Address recipe, Address plan, List<String> steps, List<String> extra, List<String> left, Map<String, String> terms,
            Calls calls, List<String> before, List<String> after) {}

    /** How often each recipe asks a model about one ticket. */
    public record Calls(int before, int after) {}

    /**
     * @param changes what was added to which catalogue
     * @param as      whose approval it was, where it needed an owner's, or null
     */
    public record Decision(Instant at, String by, String proposal, Move move, String candidate, String what,
            List<String> evidence, List<String> changes, String as) {}

    private final FileCatalogue published;
    private final FileCatalogue workshop;
    private final Candidates candidates;
    private final Live live;
    private final Wants wants;
    private final Built built;
    private final Models models;
    private final List<Together> together;
    private final Decisions decisions;
    private final Approvals approvals;
    private final Clock clock;

    public Governor(FileCatalogue published, FileCatalogue workshop, Candidates candidates, Live live, Wants wants,
            Built built, Models models, List<Together> together, Path records, Clock clock) {
        this.published = published;
        this.workshop = workshop;
        this.candidates = candidates;
        this.live = live;
        this.wants = wants;
        this.built = built;
        this.models = models;
        this.together = List.copyOf(together);
        this.decisions = new FileDecisions(records.resolve("decisions.jsonl"), Governor::older);
        this.approvals = new Approvals(decisions, clock, null);
        this.clock = clock;
    }

    /**
     * Every version in the workshop that somebody has built, in the order they were added, and then those judged together.
     * Those are left out until the workshop has all of them, since the refiner's come in later. Once one is published alone, the
     * other is judged beside it as any version is, and they are left out again.
     */
    public synchronized List<Finding> look() {
        List<Catalogue.Version> versions = versions(workshop.current()).filter(v -> !v.isPlanned()).toList();
        Optional<Address> onTrial = versions.stream().filter(v -> stage(v) == Stage.ON_TRIAL)
                .map(Catalogue.Version::address).findFirst()
                .or(() -> together.stream().filter(t -> stage(t) == Stage.ON_TRIAL).map(t -> made(t).orElseThrow().address()).findFirst());
        return Stream.concat(versions.stream().map(v -> find(v, onTrial)), together.stream()
                .filter(t -> versions.stream().map(Catalogue.Version::address).toList().containsAll(t.versions()))
                .filter(t -> t.versions().stream().map(this::isPublished).distinct().count() == 1).map(t -> find(t, onTrial))).toList();
    }

    private boolean isPublished(Address version) {
        return versions(published.current()).anyMatch(p -> p.address().equals(version));
    }

    /** The version in the workshop that somebody calls {@code name}, such as {@code policy@1.4}, held or not. */
    Address inWorkshop(String name) {
        return versions(workshop.current()).filter(v -> !v.isPlanned()).map(Catalogue.Version::address)
                .filter(a -> name.equals(a.name() + "@" + a.version().orElseThrow())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("the workshop has no version called " + name));
    }

    /** The latest recipe in the workshop with all of {@code t}'s versions in it, stopped or not; none before they are tried. */
    private Optional<Recipe> made(Together t) {
        return workshop.current().catalogue().outcomes().stream()
                .filter(r -> t.versions().stream().allMatch(v -> candidates.uses(r, v)))
                .max(Comparator.comparing(r -> r.address().version().orElseThrow()));
    }

    private Stage stage(Together t) {
        Optional<Recipe> made = made(t);
        return made.isEmpty() ? Stage.PRIVATE
                : published.current().catalogue().outcomes().stream().anyMatch(r -> r.address().equals(made.get().address())) ? Stage.PUBLISHED
                : made.get().isWithdrawn() ? Stage.WITHDRAWN : Stage.ON_TRIAL;
    }

    private static Stream<Catalogue.Version> versions(CatalogueCopy copy) {
        return copy.catalogue().capabilities().values().stream()
                .flatMap(c -> c.versions() == null ? Stream.empty() : c.versions().stream());
    }

    private Stage stage(Catalogue.Version v) {
        return isPublished(v.address()) ? Stage.PUBLISHED
                : v.isWithdrawn() ? Stage.WITHDRAWN
                : v.visibility().stage() == Visibility.Stage.SHADOW ? Stage.ON_TRIAL : Stage.PRIVATE;
    }

    private Finding find(Catalogue.Version v, Optional<Address> onTrial) {
        Stage stage = stage(v);
        if (stage == Stage.PUBLISHED || stage == Stage.WITHDRAWN) {
            return new Finding(v.address(), stage, null, null,
                    List.of(stage == Stage.PUBLISHED ? "it answers customers" : v.withdrawn()), null, null, null, null, null);
        }
        // A check is tested on its own first: one that misses something does no harm that a comparison would show.
        Built.Proof proof = v.contract() != null && v.contract().kind() == Contract.Kind.CHECK ? built.prove(v.address()) : null;
        if (proof != null && !proof.passes()) {
            List<String> why = Built.reasons(proof);
            return new Finding(v.address(), stage, null, null, why, stage != Stage.ON_TRIAL ? null
                    : proposal(Move.STOP, v.address(), "End its trial and withdraw it. Customers never saw its answers.", why), proof, null, null, null);
        }
        Candidates.Judged judged;
        Added added = null;
        List<String> evidence = new ArrayList<>();
        Recipe serving = candidates.serving();
        List<Address> versions = new ArrayList<>(models.versions(serving));
        String owner = null;
        if (wants.standsIn(v.address())) {
            versions.add(v.address());
            judged = candidates.judge(v.address());
        } else {
            Optional<Recipe> found = stage == Stage.ON_TRIAL ? Optional.of(tried(v.address()))
                    : wants.recipeWith(v.address()).map(Wants.Planned::recipe);
            if (found.isEmpty()) {
                return new Finding(v.address(), stage, null, null, List.of("today's recipe has no step it could replace, and the planner"
                        + " finds no better recipe with it"), null, proof, null, null, null);
            }
            Recipe made = found.get();
            Candidates.Whole whole = candidates.judge(v.address(), "the recipe with " + v.address(), made);
            judged = whole.judged();
            versions = models.versions(made);
            List<Recipe.Step> extra = made.steps().stream().filter(s -> Candidates.find(serving, s.capability()).isEmpty())
                    .filter(s -> !Built.same(s.capability(), v.address())).toList();
            owner = owner(extra);
            added = new Added(made.address(), made.plan(), made.steps().stream().map(Recipe.Step::name).toList(),
                    extra.stream().map(Recipe.Step::name).toList(),
                    serving.steps().stream().filter(s -> Candidates.find(made, s.capability()).isEmpty()).map(Recipe.Step::name).toList(),
                    terms(v.address()), new Calls(models.calls(serving), models.calls(made)), whole.before(), whole.after());
        }
        if (proof != null) {
            evidence.add("Tested on its own on " + proof.cases() + " tickets, " + proof.instance() + " stops every refund that isn't due,"
                    + " and passes every right answer.");
        }
        evidence.addAll(evidence(judged));
        if (added != null && added.calls().after() != added.calls().before()) {
            evidence.add("It asks a model " + added.calls().after() + " times for each ticket. Today's recipe asks " + added.calls().before() + " times.");
        }
        if (added != null) {
            evidence.add("Today's recipe promises what isn't due on " + added.before().size() + " tickets, and this one on "
                    + added.after().size() + (added.after().isEmpty() ? "" : " (" + String.join(", ", added.after()) + ")") + ".");
        }
        return next(new Subject(v.address(), slug(v.address()), stage, owner, owner(v.address()), () -> tried(v.address()), null),
                judged, proof, added, evidence, versions, onTrial);
    }

    /** {@code t} as one change: the recipe that serves with all of its versions in it, judged as a whole. */
    private Finding find(Together t, Optional<Address> onTrial) {
        Stage stage = stage(t);
        Optional<Recipe> before = made(t);
        if (stage == Stage.PUBLISHED || stage == Stage.WITHDRAWN) {
            return new Finding(before.orElseThrow().address(), stage, null, null, List.of(stage == Stage.PUBLISHED
                    ? "they answer customers" : before.get().withdrawn()), null, null, null, null, t);
        }
        for (Address v : t.versions()) {
            if (!wants.standsIn(v)) {
                throw new IllegalStateException(v + " can't take its step's place, so it can't be judged together with another");
            }
        }
        Recipe made = before.orElseGet(() -> candidates.with(t.versions(), wants.next(candidates.serving().address())));
        Candidates.Judged judged = candidates.judge(made.address(), "the recipe with " + t.words(), made).judged();
        return next(new Subject(made.address(), t.id(), stage, null, t.versions().stream().map(this::owner).filter(Objects::nonNull)
                .findFirst().orElse(null), () -> made, t), judged, null, null, evidence(judged), models.versions(made), onTrial);
    }

    /**
     * What a move is about.
     *
     * @param id        names it in a proposal's id
     * @param tries     who must approve its trial, and publishes who must approve customers getting it, or null
     * @param tried     the recipe that tries it, once there is one
     * @param together  the versions, where it is several, or null
     */
    private record Subject(Address address, String id, Stage stage, String tries, String publishes, Supplier<Recipe> tried, Together together) {}

    private List<String> evidence(Candidates.Judged judged) {
        List<String> evidence = new ArrayList<>();
        evidence.add(evals(judged));
        if (judged.cost() != null && judged.cost().after() != judged.cost().before()) {
            evidence.add(String.format(Locale.ROOT, "A thousand tickets cost $%.2f with it, and $%.2f today.",
                    judged.cost().after() * 1000, judged.cost().before() * 1000));
        }
        return evidence;
    }

    /** Where {@code it} stands by its evidence, and the move that it calls for. */
    private Finding next(Subject it, Candidates.Judged judged, Built.Proof proof, Added added, List<String> evidence,
            List<Address> versions, Optional<Address> onTrial) {
        Stage stage = it.stage();
        Recipe serving = candidates.serving();
        List<String> reasons = new ArrayList<>(reasons(judged));
        Permission.Use use = stage == Stage.PRIVATE ? Permission.Use.SHADOW : Permission.Use.SERVE;
        List<Address> unsigned = models.unsigned(versions, use);
        Needs needs = unsigned.isEmpty() ? null : new Needs(unsigned, use);
        if (needs != null) {
            reasons.replaceAll(r -> r.replace("nothing holds it", "nothing else holds it"));
            reasons.add(0, needs.words());
        }
        int trialOf = trialOf(serving);
        if (stage == Stage.PRIVATE) {
            boolean free = onTrial.isEmpty();
            if (judged.state() == Candidates.State.READY && !free) {
                reasons.add("it waits for the trial of " + onTrial.get() + " to end: one at a time, so that a difference"
                        + " can be put down to one of them");
            }
            if (judged.cost() != null) {
                evidence.add(String.format(Locale.ROOT, "A trial has it answer %d live tickets beside today's version, which costs about $%.3f.",
                        trialOf, trialOf * judged.cost().after()));
            }
            return new Finding(it.address(), stage, judged, null, reasons, judged.state() != Candidates.State.READY || !free || needs != null ? null
                    : proposal(Move.TRY, it, "Answer live tickets with it too, beside today's version."
                            + " Customers go on getting today's answers.", evidence).ownedBy(it.tries()), proof, added, needs, it.together());
        }
        Live.Trial trial = live.trial(serving, it.tried().get(), trialOf);
        evidence.add(tickets(trial));
        if (!trial.read(Live.Better.OLD).isEmpty() && judged.state() != Candidates.State.HELD) {
            reasons.clear(); // a person's word holds it, so what the eval set didn't find is beside the point
        }
        reasons.addAll(reasons(trial));
        Proposal next = judged.state() == Candidates.State.HELD || !trial.read(Live.Better.OLD).isEmpty()
                ? proposal(Move.STOP, it, it.together() == null ? "End its trial and withdraw it. Customers never saw its answers."
                        : "End the trial and withdraw the recipe. Customers never saw its answers, and nothing is put down to either version.", evidence)
                : needs == null && judged.state() == Candidates.State.READY && trial.compared() >= trial.needed() && trial.unread().isEmpty()
                        ? proposal(Move.PUBLISH, it, "Publish it: customers get its answers from now on.", evidence).ownedBy(it.publishes())
                        : null;
        return new Finding(it.address(), stage, judged, trial, reasons, next, proof, added, needs, it.together());
    }

    /** How many live tickets a trial needs. */
    private int trialOf(Recipe serving) {
        Expectation expected = candidates.expectation(serving);
        if (expected.live() == null) {
            throw new IllegalStateException("the expectation of " + Support.OUTCOME + " doesn't say how long a trial is");
        }
        return expected.live().compared();
    }

    /** Whose work a recipe would use for the first time, by its {@code extra} steps, or null where the catalogue names nobody. */
    private String owner(List<Recipe.Step> extra) {
        List<String> owners = extra.stream().map(Recipe.Step::capability).flatMap(c -> published.current().entries().stream()
                .filter(e -> e.address().equals(Address.of(c.kind(), c.name())) && e.aspects().containsKey("owner"))
                .map(e -> e.aspects().get("owner").body().path("name").asText())).distinct().toList();
        if (owners.size() > 1) {
            throw new IllegalStateException("one approval can't speak for " + String.join(" and ", owners));
        }
        return owners.isEmpty() ? null : owners.get(0);
    }

    private Map<String, String> terms(Address version) {
        Map<String, String> out = new LinkedHashMap<>();
        Models.of(version).flatMap(models::permission).ifPresent(p -> p.instead().forEach((from, to) -> out.put(from.toString(), to.toString())));
        return out;
    }

    /**
     * Puts on record that somebody signed for customers' tickets to go to {@code model} for {@code use}, on the terms already
     * there. What was signed for before still stands.
     */
    public synchronized Decision permit(String model, String use, String by) {
        Permission.Use asked = Permission.Use.of(use);
        Address address = Address.of("model", model);
        Permission now = models.permission(address)
                .orElseThrow(() -> new IllegalArgumentException("the catalogue says nothing about what " + address + " may be sent"));
        if (now.covers(asked)) {
            throw new IllegalArgumentException(now.by() + " signed for that on " + now.on());
        }
        ObjectNode body = (ObjectNode) aspects(published, address).get("permission");
        body.withArray("uses").add(asked.word());
        body.put("by", by).put("on", LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC).toString());
        String what = "Customers' tickets may go to " + model + (asked == Permission.Use.EVAL ? " as test cases."
                : asked == Permission.Use.SHADOW ? " to be answered in a trial, beside today's version." : " to answer customers.");
        List<String> terms = now.instead().entrySet().stream().map(e -> "It may not be sent a customer's "
                + e.getKey().name() + " as it is, only one that is " + e.getValue().toString().replaceFirst("^.* is ", "").replace(", ", " and ")
                + ".").toList();
        // Nobody proposed it, so what this demo calls it goes in the details.
        return own(approvals.byHand(by, word(Move.PERMIT), address, what, terms,
                List.of(add(published, address, Map.of("permission", body), what, by)),
                called("permit-" + model + "-" + asked.word()), false));
    }

    private static Proposal proposal(Move move, Subject it, String what, List<String> evidence) {
        return new Proposal(move.name().toLowerCase() + "-" + it.id(), move, it.address(), what, List.copyOf(evidence), null);
    }

    private Proposal proposal(Move move, Address candidate, String what, List<String> evidence) {
        return new Proposal(move.name().toLowerCase() + "-" + slug(candidate), move, candidate, what, List.copyOf(evidence), null);
    }

    /** Names a version in a proposal's id. */
    private String slug(Address candidate) {
        // The same version on another model is told apart by its model.
        String model = versions(published.current()).map(Catalogue.Version::address)
                .anyMatch(p -> Built.same(p, candidate) && p.version().equals(candidate.version()) && !p.equals(candidate))
                ? Models.of(candidate).map(m -> "-" + m.name()).orElse("") : "";
        return candidate.name() + "-" + candidate.version().orElseThrow() + model;
    }

    /** The recipe in the workshop that tries {@code candidate}. */
    private Recipe tried(Address candidate) {
        return workshop.current().catalogue().outcomes().stream().filter(r -> !r.isWithdrawn())
                .filter(r -> candidates.uses(r, candidate)).findFirst()
                .orElseThrow(() -> new IllegalStateException("no recipe in the workshop tries " + candidate));
    }

    /** Who owns the rules that {@code candidate} follows, if it was built because they asked for it, or null. */
    private String owner(Address candidate) {
        return workshop.current().entries().stream().filter(e -> Built.same(e.address(), candidate) && e.aspects().containsKey("demand"))
                .map(e -> e.aspects().get("demand").body().path("owner").asText()).findFirst().orElse(null);
    }

    public List<Decision> decisions() {
        return decisions.all().stream().map(Governor::own).toList();
    }

    /** A proposal as the framework knows it: its owner approves it, or anyone does where it has none. */
    private static dev.amorphic.approval.Proposal shared(Proposal p) {
        return new dev.amorphic.approval.Proposal(p.id(), word(p.move()), p.candidate(), p.what(), p.evidence(),
                p.owner() == null ? Approvers.anyone() : Approvers.named(p.owner()), null, null, false);
    }

    private static String word(Move move) {
        return move.name().toLowerCase(Locale.ROOT);
    }

    private static JsonNode called(String id) {
        return JsonNodeFactory.instance.objectNode().put("called", id);
    }

    /** A decision as this demo shows it, from the shared shape. */
    static Decision own(dev.amorphic.approval.Decision d) {
        return new Decision(d.at(), d.by(), d.proposal() != null ? d.proposal() : d.details().path("called").asText(),
                Move.valueOf(d.kind().toUpperCase(Locale.ROOT)), d.subject().toString(), d.why(), d.evidence(), d.changes(), d.as());
    }

    /** A decision written before the shared shape, in it: a permission was signed by hand, and any other move was made. */
    static dev.amorphic.approval.Decision older(JsonNode line) {
        Decision d;
        try {
            d = FileDecisions.json().treeToValue(line, Decision.class);
        } catch (IOException e) {
            throw new UncheckedIOException("can't read a decision written before " + dev.amorphic.approval.Decision.SCHEMA, e);
        }
        boolean signed = d.move() == Move.PERMIT;
        return new dev.amorphic.approval.Decision(dev.amorphic.approval.Decision.SCHEMA, d.at(), null, d.by(), d.as(),
                signed ? dev.amorphic.approval.Decision.BY_HAND : dev.amorphic.approval.Decision.MADE, signed ? null : d.proposal(),
                word(d.move()), Address.parse(d.candidate()), d.what(), d.evidence(), d.changes(),
                signed ? called(d.proposal()) : null, null);
    }

    /**
     * Makes the move {@code id} proposes, if it is still proposed: the evidence is looked at again first.
     *
     * @param as whose approval it is, or null; a proposal about what someone owns needs theirs
     * @throws IllegalArgumentException if it isn't proposed now, or is for someone else to approve
     */
    public synchronized Decision approve(String id, String by, String as) {
        List<Finding> found = look();
        Proposal p = Stream.concat(wants.look().stream().map(Wants.Want::proposal), found.stream().map(Finding::proposal))
                .filter(x -> x != null && x.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("nothing called " + id + " is proposed now"));
        if (p.owner() != null && !p.owner().equals(as)) {
            throw new IllegalArgumentException(id + " is for " + p.owner() + " to approve, since it rests on what is theirs"
                    + (as == null ? "" : "; not " + as));
        }
        Together several = found.stream().filter(f -> f.proposal() == p).map(Finding::together).filter(Objects::nonNull).findFirst().orElse(null);
        Approvals.Answer answer = approvals.carryOut(id, List.of(shared(p)), by, p.owner(), x -> switch (p.move()) {
            case TRY -> beginTrial(p, several, as == null ? by : by + " for " + as);
            case PUBLISH -> publish(p, several, as == null ? by : by + " for " + as);
            case STOP -> stop(p, several, by);
            case WANT -> List.of(add(published, p.candidate(), wants.withWant(p.id()), "A new want.", by));
            case DEMAND -> demand(p, by + " for " + as);
            case PERMIT -> throw new IllegalStateException("a permission is signed, not proposed");
        });
        return switch (answer) {
            case Approvals.Answer.Complete made -> own(made.recorded());
            case Approvals.Answer.Refused refused -> throw new IllegalArgumentException(refused.why());
            default -> throw new IllegalStateException("an approval came to " + answer);
        };
    }

    /**
     * The serving recipe with the new version in its place, or several in theirs, or the planner's with a step it doesn't have,
     * added to the workshop to be compared and never served.
     */
    private List<String> beginTrial(Proposal p, Together several, String by) {
        Recipe serving = candidates.serving();
        Map<String, JsonNode> aspects = aspects(published, serving.address());
        Address next = wants.next(serving.address());
        if (several != null) {
            several.versions().forEach(v -> replace(aspects, serving, v));
        } else if (!wants.standsIn(p.candidate())) {
            Wants.Planned planned = wants.recipeWith(p.candidate()).orElseThrow();
            aspects.putAll(PlannedRecipes.aspects(planned.recipe(), planned.catalogueChangeNumber()));
        } else {
            replace(aspects, serving, p.candidate());
        }
        JsonNode shadow = JsonNodeFactory.instance.objectNode().put("stage", "shadow");
        aspects.put("visibility", shadow);
        if (several != null) {
            // Only the recipe is on trial: the versions' own entries say how each did alone.
            return List.of(add(workshop, next, aspects, "On trial: " + serving.address() + " with " + several.words() + ".", by));
        }
        return List.of(add(workshop, next, aspects, "On trial: " + serving.address() + " with " + p.candidate() + ".", by),
                add(workshop, p.candidate(), Map.of("visibility", shadow), "On trial.", by));
    }

    /** Puts {@code version} in its step's place in the recipe that {@code aspects} hold. */
    private static void replace(Map<String, JsonNode> aspects, Recipe serving, Address version) {
        String replaced = Candidates.step(serving, version).name();
        aspects.remove("plan"); // no longer what the planner made
        aspects.get("recipe").path("steps").forEach(s -> {
            if (s.path("name").asText().equals(replaced)) {
                ((ObjectNode) s).put("capability", Address.of(version.kind(), version.name())
                        .at(version.version().orElseThrow().toString()).toString()).remove("planned");
            }
        });
    }

    private List<String> publish(Proposal p, Together several, String by) {
        Address recipe = several == null ? tried(p.candidate()).address() : p.candidate();
        List<Address> versions = several == null ? List.of(p.candidate()) : several.versions();
        Map<String, JsonNode> outcome = aspects(workshop, recipe);
        outcome.remove("visibility");
        // A want approved while it was on trial is wanted of it too.
        JsonNode wanted = aspects(published, candidates.serving().address()).get("wants");
        if (wanted != null) {
            outcome.put("wants", wanted);
        }
        List<String> changes = new ArrayList<>();
        // Two versions of steps that are published already bring no new step.
        Address capability = Address.of(versions.get(0).kind(), versions.get(0).name());
        if (published.current().entries().stream().noneMatch(e -> e.address().equals(capability))) {
            changes.addAll(built.addSchemas(published, NAME));
            Map<String, JsonNode> about = aspects(workshop, capability);
            about.put("owner", JsonNodeFactory.instance.objectNode().put("name", p.owner()));
            changes.add(add(published, capability, about, "A step built to order.", by));
        }
        // The version first: a recipe naming one the catalogue doesn't hold would stop every ticket.
        for (Address v : versions) {
            Map<String, JsonNode> version = aspects(workshop, v);
            version.remove("visibility");
            version.remove("lifecycle"); // stopped when it was tried alone, perhaps; with the others it has passed
            changes.add(add(published, v, version, "Published after its trial.", by));
        }
        changes.add(add(published, recipe, outcome, "Published after its trial, with "
                + (several == null ? p.candidate() : several.words()) + ".", by));
        return changes;
    }

    /** A version in the workshop that nobody has built yet: what it must do, and why it is asked for. */
    private List<String> demand(Proposal p, String by) {
        Wants.Asked asked = wants.asked(p.id());
        Address capability = Address.of(p.candidate().kind(), p.candidate().name());
        List<String> changes = new ArrayList<>();
        if (workshop.current().entries().stream().noneMatch(e -> e.address().equals(capability))) {
            changes.add(add(workshop, capability, asked.capability(), "Asked for.", by));
        }
        changes.add(add(workshop, p.candidate(), asked.version(), "Asked for: nobody has built it yet.", by));
        return changes;
    }

    private List<String> stop(Proposal p, Together several, String by) {
        JsonNode withdrawn = JsonNodeFactory.instance.objectNode().put("withdrawn", "Its trial was stopped. "
                + String.join(" ", p.evidence()));
        if (several != null) {
            return List.of(add(workshop, p.candidate(), Map.of("lifecycle", withdrawn), "Trial stopped.", by));
        }
        return List.of(add(workshop, tried(p.candidate()).address(), Map.of("lifecycle", withdrawn), "Trial stopped.", by),
                add(workshop, p.candidate(), Map.of("lifecycle", withdrawn), "Trial stopped.", by));
    }

    private static Map<String, JsonNode> aspects(FileCatalogue catalogue, Address address) {
        Entry entry = catalogue.current().entries().stream().filter(e -> e.address().equals(address)).findFirst().orElseThrow();
        Map<String, JsonNode> out = new LinkedHashMap<>();
        entry.aspects().forEach((name, aspect) -> out.put(name, aspect.body().deepCopy()));
        return out;
    }

    private static String add(FileCatalogue to, Address entry, Map<String, JsonNode> aspects, String note, String by) {
        return Built.added(to, NAME, entry, aspects, note + " Approved by " + by + ".");
    }

    private String evals(Candidates.Judged j) {
        int lost = j.slices().stream().mapToInt(s -> s.lost().size()).sum();
        int gained = j.slices().stream().mapToInt(s -> s.gained().size()).sum();
        int unsteady = j.slices().stream().mapToInt(s -> s.unsteady().size()).sum();
        return "On " + j.compared() + " of the " + j.cases() + " tickets of " + candidates.evalSet() + ", " + j.instance()
                + " gains " + gained + (gained == 1 ? " customer" : " customers") + " (wrong today, right with it) and loses " + lost
                + " (right today, wrong with it), against " + j.publishedInstance() + "."
                + (unsteady == 0 ? "" : " " + unsteady + (unsteady == 1 ? " is" : " are") + " unsteady, and not counted.");
    }

    private static String tickets(Live.Trial t) {
        List<String> out = new ArrayList<>();
        for (Live.Better better : Live.Better.values()) {
            List<String> read = t.read(better);
            if (!read.isEmpty()) {
                out.add(switch (better) {
                    case NEW -> "the new answer is right on ";
                    case OLD -> "today's answer is right on ";
                    case BOTH -> "either would do on ";
                    case NEITHER -> "neither is right on ";
                } + read.size() + " (" + String.join(", ", read) + ")");
            }
        }
        return "On " + t.compared() + " live tickets, " + t.same() + " are decided the same"
                + (out.isEmpty() ? "" : "; of the others, a person says " + String.join(", ", out)) + ".";
    }

    static List<String> reasons(Live.Trial t) {
        List<String> out = new ArrayList<>();
        List<String> worse = t.read(Live.Better.OLD);
        if (!worse.isEmpty()) {
            out.add("a person says it would answer " + worse.size() + (worse.size() == 1 ? " live ticket" : " live tickets")
                    + " worse (" + String.join(", ", worse) + ")");
        }
        if (t.compared() < t.needed()) {
            out.add(t.compared() + " of the " + t.needed() + " live tickets a trial needs have been answered by both");
        }
        if (!t.unread().isEmpty()) {
            out.add(t.unread().size() + (t.unread().size() == 1 ? " is" : " are") + " decided differently, and nobody has said"
                    + " which answer is right (" + String.join(", ", t.unread()) + ")");
        }
        if (!t.wording().lost().isEmpty()) {
            out.add("the judge would not send " + t.wording().lost().size() + " of its live replies where it would send today's ("
                    + String.join(", ", t.wording().lost()) + "), for a person to read");
        }
        return out;
    }

    static List<String> reasons(Candidates.Judged j) {
        List<String> out = new ArrayList<>();
        for (EvalGate.Slice s : j.slices()) {
            if (s.held() == EvalGate.Held.NOT_HELD) {
                continue;
            }
            String lost = s.lost().size() + (s.lost().size() == 1 ? " customer" : " customers") + " answered right today would"
                    + " be answered wrong, in \"" + s.name() + "\" (" + String.join(", ", s.lost()) + ")";
            out.add(lost + (s.held() == EvalGate.Held.NONE_MAY_BE_LOST ? ": no customer there may be worse off"
                    : ": chance would do this about 1 time in " + s.oneTimeIn()));
        }
        if (out.isEmpty()) {
            j.slices().stream().filter(EvalGate.Slice::losingSoFar).forEach(s -> out.add("losing more than it gains so far in \""
                    + s.name() + "\" (" + s.lost().size() + " lost, " + s.gained().size() + " gained, " + s.cases() + " of "
                    + s.of() + " compared), which is judged once all " + s.of() + " are"));
            out.add(j.compared() < j.cases()
                    ? j.compared() + " of " + j.cases() + " tickets compared so far, and nothing holds it yet"
                    : "all " + j.cases() + " tickets compared, and nothing holds it");
        }
        if (j.wording() != null && !j.wording().lost().isEmpty()) {
            out.add("the judge would no longer send " + j.wording().lost().size() + (j.wording().lost().size() == 1 ? " reply" : " replies")
                    + " it would send today (" + String.join("; ", j.wording().lost()) + "), for a person to read");
        }
        return out;
    }
}
