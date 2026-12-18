package dev.amorphic.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.catalogue.PlannedRecipes;
import dev.amorphic.composer.Recipe;
import dev.amorphic.expectation.EvalGate;
import dev.amorphic.expectation.Expectation;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * What the governor says of each version in the workshop, and the next move it proposes. A version that passes the gate on
 * the eval set is proposed for a trial beside what serves; one that then does as well on live tickets is proposed for
 * publishing; one on trial that turns out worse, for stopping. It also proposes what the outcome should ask for that it
 * doesn't, and a step to meet it where there is none ({@link Wants}). Nothing moves until a person approves, and each approval is
 * recorded with the evidence it rested on.
 */
public final class Governor {

    /** The name it writes to the catalogues under. */
    static final String NAME = "governor";

    /** How far a version has come. */
    public enum Stage { PRIVATE, ON_TRIAL, PUBLISHED, WITHDRAWN }

    public enum Move { TRY, PUBLISH, STOP, WANT, DEMAND }

    /**
     * @param candidate the version it is about; for a want, the outcome
     * @param evidence  what it rests on, in words, naming the instances and tickets
     * @param owner     who must approve it, or null when it needs no one in particular
     */
    public record Proposal(String id, Move move, Address candidate, String what, List<String> evidence, String owner) {}

    /**
     * @param judged   how it does on the eval set, or null once it is published or withdrawn
     * @param trial    how it does on live tickets, or null unless it is on trial
     * @param reasons  why it stands where it does, in words, what holds it first
     * @param proposal the next move, or null when there is none to make yet
     */
    public record Finding(Address candidate, Stage stage, Candidates.Judged judged, Live.Trial trial, List<String> reasons,
            Proposal proposal) {}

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
    private final Lines<Decision> decisions;
    private final Clock clock;

    public Governor(FileCatalogue published, FileCatalogue workshop, Candidates candidates, Live live, Wants wants,
            Path records, Clock clock) {
        this.published = published;
        this.workshop = workshop;
        this.candidates = candidates;
        this.live = live;
        this.wants = wants;
        this.decisions = new Lines<>(records.resolve("decisions.jsonl"), Decision.class);
        this.clock = clock;
    }

    /** Every version in the workshop that somebody has built, in the order they were added. */
    public synchronized List<Finding> look() {
        List<Catalogue.Version> versions = versions(workshop.current()).filter(v -> !v.isPlanned()).toList();
        Optional<Address> onTrial = versions.stream().filter(v -> stage(v) == Stage.ON_TRIAL)
                .map(Catalogue.Version::address).findFirst();
        return versions.stream().map(v -> find(v, onTrial)).toList();
    }

    private static Stream<Catalogue.Version> versions(CatalogueCopy copy) {
        return copy.catalogue().capabilities().values().stream()
                .flatMap(c -> c.versions() == null ? Stream.empty() : c.versions().stream());
    }

    private Stage stage(Catalogue.Version v) {
        return versions(published.current()).anyMatch(p -> p.address().equals(v.address())) ? Stage.PUBLISHED
                : v.isWithdrawn() ? Stage.WITHDRAWN
                : v.visibility().stage() == Visibility.Stage.SHADOW ? Stage.ON_TRIAL : Stage.PRIVATE;
    }

    private Finding find(Catalogue.Version v, Optional<Address> onTrial) {
        Stage stage = stage(v);
        if (stage == Stage.PUBLISHED || stage == Stage.WITHDRAWN) {
            return new Finding(v.address(), stage, null, null,
                    List.of(stage == Stage.PUBLISHED ? "it answers customers" : v.withdrawn()), null);
        }
        Candidates.Judged judged = candidates.judge(v.address());
        List<String> reasons = new ArrayList<>(reasons(judged));
        List<String> evidence = new ArrayList<>(List.of(evals(judged)));
        if (stage == Stage.PRIVATE) {
            boolean free = onTrial.isEmpty();
            if (judged.state() == Candidates.State.READY && !free) {
                reasons.add("it waits for the trial of " + onTrial.get() + " to end: one at a time, so that a difference"
                        + " can be put down to one of them");
            }
            return new Finding(v.address(), stage, judged, null, reasons, judged.state() != Candidates.State.READY || !free ? null
                    : proposal(Move.TRY, v.address(), "Answer live tickets with it too, beside the version that serves."
                            + " Customers go on getting today's answers.", evidence));
        }
        Expectation expected = candidates.expectation(candidates.serving());
        if (expected.live() == null) {
            throw new IllegalStateException("the expectation of " + Support.OUTCOME + " doesn't say how long a trial is");
        }
        Live.Trial trial = live.trial(candidates.serving(), tried(v.address()), expected.live().compared());
        evidence.add(tickets(trial));
        if (!trial.read(Live.Better.OLD).isEmpty() && judged.state() != Candidates.State.HELD) {
            reasons.clear(); // a person's word holds it, so what the eval set didn't find is beside the point
        }
        reasons.addAll(reasons(trial));
        Proposal next = judged.state() == Candidates.State.HELD || !trial.read(Live.Better.OLD).isEmpty()
                ? proposal(Move.STOP, v.address(), "End its trial and withdraw it. Customers never saw its answers.", evidence)
                : judged.state() == Candidates.State.READY && trial.compared() >= trial.needed() && trial.unread().isEmpty()
                        ? proposal(Move.PUBLISH, v.address(), "Publish it: customers get its answers from now on.", evidence)
                        : null;
        return new Finding(v.address(), stage, judged, trial, reasons, next);
    }

    private static Proposal proposal(Move move, Address candidate, String what, List<String> evidence) {
        return new Proposal(move.name().toLowerCase() + "-" + candidate.name() + "-" + candidate.version().orElseThrow(),
                move, candidate, what, List.copyOf(evidence), null);
    }

    /** The recipe in the workshop that tries {@code candidate}. */
    private Recipe tried(Address candidate) {
        return workshop.current().catalogue().outcomes().stream().filter(r -> !r.isWithdrawn())
                .filter(r -> Candidates.step(r, candidate).capability().matches(candidate)).findFirst()
                .orElseThrow(() -> new IllegalStateException("no recipe in the workshop tries " + candidate));
    }

    public List<Decision> decisions() {
        return decisions.all();
    }

    /**
     * Makes the move {@code id} proposes, if it is still proposed: the evidence is looked at again first.
     *
     * @param as whose approval it is, or null; a proposal about what someone owns needs theirs
     * @throws IllegalArgumentException if it isn't proposed now, or is for someone else to approve
     */
    public synchronized Decision approve(String id, String by, String as) {
        Proposal p = Stream.concat(wants.look().stream().map(Wants.Want::proposal), look().stream().map(Finding::proposal))
                .filter(x -> x != null && x.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("nothing called " + id + " is proposed now"));
        if (p.owner() != null && !p.owner().equals(as)) {
            throw new IllegalArgumentException(id + " is for " + p.owner() + " to approve, since they own the rules it would"
                    + " follow" + (as == null ? "" : "; not " + as));
        }
        List<String> changes = switch (p.move()) {
            case TRY -> beginTrial(p, by);
            case PUBLISH -> publish(p, by);
            case STOP -> stop(p, by);
            case WANT -> List.of(add(published, p.candidate(), wants.withWant(p.id()), "A new want.", by));
            case DEMAND -> demand(p, by + " for " + as);
        };
        Decision d = new Decision(clock.instant(), by, p.id(), p.move(), p.candidate().toString(), p.what(), p.evidence(), changes, p.owner());
        decisions.add(d);
        return d;
    }

    /** The serving recipe with the new version in its place, added to the workshop to be compared and never served. */
    private List<String> beginTrial(Proposal p, String by) {
        Recipe serving = candidates.serving();
        Map<String, JsonNode> aspects = aspects(published, serving.address());
        String replaced = Candidates.step(serving, p.candidate()).name();
        aspects.get("recipe").path("steps").forEach(s -> {
            if (s.path("name").asText().equals(replaced)) {
                ((ObjectNode) s).put("capability", Address.of(p.candidate().kind(), p.candidate().name())
                        .at(p.candidate().version().orElseThrow().toString()).toString());
            }
        });
        JsonNode shadow = JsonNodeFactory.instance.objectNode().put("stage", "shadow");
        aspects.put("visibility", shadow);
        // Withdrawn recipes keep their numbers, so the next one is after the highest in either catalogue.
        Address next = Stream.of(published, workshop)
                .map(c -> PlannedRecipes.next(serving.address(), c.current().catalogue()))
                .max((a, b) -> a.version().orElseThrow().compareTo(b.version().orElseThrow())).orElseThrow();
        return List.of(add(workshop, next, aspects, "On trial: " + serving.address() + " with " + p.candidate() + ".", by),
                add(workshop, p.candidate(), Map.of("visibility", shadow), "On trial.", by));
    }

    private List<String> publish(Proposal p, String by) {
        Address recipe = tried(p.candidate()).address();
        Map<String, JsonNode> version = aspects(workshop, p.candidate());
        version.remove("visibility");
        Map<String, JsonNode> outcome = aspects(workshop, recipe);
        outcome.remove("visibility");
        // A want approved while it was on trial is wanted of it too.
        JsonNode wanted = aspects(published, candidates.serving().address()).get("wants");
        if (wanted != null) {
            outcome.put("wants", wanted);
        }
        // The version first: a recipe naming one the catalogue doesn't hold would stop every ticket.
        return List.of(add(published, p.candidate(), version, "Published after its trial.", by),
                add(published, recipe, outcome, "Published after its trial, with " + p.candidate() + ".", by));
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

    private List<String> stop(Proposal p, String by) {
        JsonNode withdrawn = JsonNodeFactory.instance.objectNode().put("withdrawn", "Its trial was stopped. "
                + String.join(" ", p.evidence()));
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
        return switch (to.append(NAME, entry, aspects, note + " Approved by " + by + ".")) {
            case FileCatalogue.Added a -> to.address() + ", change " + a.version() + ": " + entry;
            case FileCatalogue.Refused r -> throw new IllegalStateException(r.reason());
        };
    }

    private String evals(Candidates.Judged j) {
        int lost = j.slices().stream().mapToInt(s -> s.lost().size()).sum();
        int gained = j.slices().stream().mapToInt(s -> s.gained().size()).sum();
        int unsteady = j.slices().stream().mapToInt(s -> s.unsteady().size()).sum();
        return "On " + j.compared() + " of the " + j.cases() + " tickets of " + candidates.evalSet() + ", " + j.instance()
                + " gains " + gained + " and loses " + lost + " against " + j.publishedInstance() + ", with " + unsteady
                + " unsteady.";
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
