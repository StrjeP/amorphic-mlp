package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
import dev.amorphic.approval.CatalogueChange;
import dev.amorphic.approval.Decisions;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Recipe;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.expectation.Cycles;
import dev.amorphic.expectation.Differs;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.expectation.Fallback;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The governor for the report's deliveries: it reads how each night stands against the expectations, and proposes
 * what their policies say.
 *
 * <ul>
 *   <li>A recipe on trial that met its expectation the nights it needs is proposed for publishing (its happy path,
 *       {@code promote}). Every team owning a step of the recipe it replaces approves, each recorded with the evidence
 *       it saw; then the proposal waits for the next night's run, and publishes only if that run meets its expectation
 *       too (decisions 15 and 26). An owner may withdraw its approval meanwhile, with a cause, and a breach stops the
 *       wait: the approvals are kept, marked as given on earlier evidence, and each owner approves again.</li>
 *   <li>One whose own report was wrong is proposed for withdrawal, with the evidence as its reason (decision 22); a
 *       late night only holds.</li>
 *   <li>Once published, the old recipe is held in shadow as the fallback, per cycle: each cycle the report has is let
 *       go after the clean runs its expectation asks for, and on a night none of its cycles is held for, the fallback
 *       doesn't run (decision 21). Once every cycle is let go, retiring it is proposed to its owners.</li>
 *   <li>A team's staging location that no recipe still running writes is proposed for retirement to its owner.</li>
 * </ul>
 *
 * <p>Publishing moves the names: the live name shows the report the trial already delivered, and the old recipe
 * swaps into shadow; nothing is rebuilt. Falling back is the same change in reverse, allowed without a proposal and
 * recorded with who did it. Every decision, approvals included, is appended to the decisions log, and the state of
 * each proposal is read back from it.
 *
 * <p>What it looks for and what its changes do are the demo's own. Approving, withdrawing, the wait being stopped and
 * the record are the framework's ({@link Approvals}): each decision is written as {@code pkg:schema/decision@1.0},
 * its moves and what was rebuilt in its details, and read back as this demo's {@link Decision}. Lines written before
 * that are read as they were.
 */
public final class Governance {

    static final String GOVERNOR = "governor";

    static final String APPROVAL = "approval";
    static final String APPROVAL_WITHDRAWN = "approval-withdrawn";
    static final String WAIT_STOPPED = "wait-stopped";
    static final String PUBLISH = "publish";
    static final String WITHDRAW = "withdraw";
    static final String FALL_BACK = "fall-back";
    static final String RETIRE = "retire";
    static final String SIGN_OFF = "sign-off";
    static final String CORRECT = "correct";

    /** Decisions that close every round of approvals about their subject. */
    private static final Set<String> CLOSES = Set.of(PUBLISH, WITHDRAW, FALL_BACK, RETIRE);

    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private static final JsonNodeFactory F = JsonNodeFactory.instance;
    private static final Set<String> RECIPE_ASPECTS = Set.of("about", "recipe", "plan", "differs");

    private final FileCatalogue published;
    private final FileCatalogue workshop;
    private final Deliveries deliveries;
    private final DeliveryLog log;
    private final Path file;
    private final Clock clock;
    private final Decisions decisions;
    private final Approvals approvals;

    public Governance(FileCatalogue published, FileCatalogue workshop, Deliveries deliveries, DeliveryLog log,
            Path file, Clock clock) {
        this.published = published;
        this.workshop = workshop;
        this.deliveries = deliveries;
        this.log = log;
        this.file = file;
        this.clock = clock;
        this.decisions = file == null ? Decisions.inMemory() : new FileDecisions(file, Governance::older);
        this.approvals = new Approvals(decisions, clock, this::latestNight);
    }

    /** One catalogue change a decision makes: which catalogue, which entry, the aspects it sets, and why. */
    public record Change(String catalogue, String entry, Map<String, JsonNode> aspects, String note) {}

    /** A name moved by a decision: the environment, and the dataset it shows now (already made). */
    public record Move(String environment, String night, String dataset, String from) {}

    /**
     * An owner a proposal waits for: the steps or location of theirs it concerns, and when they approved (null if they
     * haven't), on which night's evidence; or when they approved before the wait stopped, and must approve again.
     */
    public record Owner(String owner, List<String> concerns, Instant approved, String night, Instant earlier) {}

    /**
     * What the governor proposes: its kind ({@code publish}, {@code withdraw} or {@code retire}), its subject (a recipe
     * or a location), why, the evidence it rests on, the catalogue changes approving it makes, the names it moves, the
     * owners who approve it (none: any one person may), and where it stands.
     */
    public record Proposal(String id, String kind, String subject, String why, List<String> evidence,
            List<Change> changes, List<Move> moves, List<Owner> owners, String state) {

        boolean approvedByAll() {
            return !owners.isEmpty() && owners.stream().allMatch(o -> o.approved() != null);
        }
    }

    /**
     * A decision, as recorded: when, by whom, its kind, the proposal it is about, its subject, the latest night it was
     * made on, why, the evidence it relied on, the catalogue changes made (each named with its catalogue and change
     * number), the names moved, what was rebuilt (nothing; null for an approval, which changes nothing itself), and the
     * owner it was made for, where somebody else answered for them (null: they answered for themselves).
     */
    public record Decision(Instant at, String by, String kind, String proposal, String subject, String night,
            String why, List<String> evidence, List<String> changes, List<Move> moves, String rebuilt, String as) {}

    /** What approving did: the decisions recorded, or why it was refused. */
    public record Outcome(List<Decision> decisions, String refused) {

        static Outcome refused(String why) {
            return new Outcome(List.of(), why);
        }
    }

    /** The approvals and the record they are kept in, for what else is decided in this demo (act 2's orders). */
    Approvals approvals() {
        return approvals;
    }

    Decisions log() {
        return decisions;
    }

    /** What the governor proposes now. */
    public synchronized List<Proposal> proposals() {
        published.check();
        workshop.check();
        Deliveries.View view = deliveries.view(null);
        List<Proposal> out = new ArrayList<>();
        Deliveries.Trial trial = view.trial();
        if (trial != null && "trial".equals(trial.role())) {
            Address recipe = Address.parse(trial.recipe());
            Optional<Deliveries.Night> last = view.nights().stream().filter(n -> n.shadow() != null
                    && !"waiting".equals(n.shadow().state()) && !"chasing".equals(n.shadow().state()))
                    .reduce((a, b) -> b);
            if (last.isPresent() && "breached".equals(last.get().shadow().state()) && wrong(last.get())) {
                out.add(withdraw(recipe, last.get()));
            } else if (trial.ready() || approvals.round(standingOf("publish-" + version(recipe), recipe.toString(),
                    Map.of())).stream().anyMatch(d -> d.how().equals(dev.amorphic.approval.Decision.APPROVED))) {
                out.add(publish(recipe, trial, view));
            }
        }
        if (trial != null && "fallback".equals(trial.role())) {
            Deliveries.Held fallback = held(view);
            if (fallback != null && fallback.released()) {
                out.add(retire(Address.parse(trial.recipe()), fallback));
            }
        }
        for (Deliveries.Staging s : deliveries.staging()) {
            if (s.unused()) {
                out.add(retire(s));
            }
        }
        for (Deliveries.Night n : view.nights()) {
            if (n.shadow() != null && Deliveries.HELD.equals(n.shadow().state()) && n.match() != null) {
                out.add(signOff(n));
            }
        }
        Proposal correct = correct(view);
        if (correct != null) {
            out.add(correct);
        }
        return out;
    }

    /**
     * Signing off a night's rows that the newer recipe says may differ but its rule doesn't account for: shown with
     * both figures, for the location's owner to check. Signed off, they are kept with the recipe's {@code differs},
     * which marks it validated by hand, and they join the regression cases.
     */
    private Proposal signOff(Deliveries.Night night) {
        Address recipe = Address.parse(night.match().newer());
        Differs differs = deliveries.differs(recipe);
        String owner = deliveries.locationOwner();
        List<Differs.Row> rows = night.match().rows().stream().filter(r -> r.kind() == Differs.Kind.TO_SIGN_OFF)
                .toList();
        List<String> evidence = rows.stream().map(r -> r.key() + ": " + r.was().entrySet().stream()
                .map(e -> e.getKey() + " was " + e.getValue() + ", " + version(recipe) + " makes it "
                        + r.now().get(e.getKey())).reduce((a, b) -> a + "; " + b).orElse("") + "; " + r.why()
                        .replaceFirst("^[a-z]+ moved by [-0-9.]+; ", "")).toList();
        String id = "sign-off-" + version(recipe) + "-" + night.night();
        Differs signed = differs.signedOff(new Differs.SignOff(night.night(), rows.stream().map(Differs.Row::key)
                .toList(), owner, "checked by hand: the difference is the fix's"));
        List<Owner> owners = owners(id, recipe.toString(), Map.of(owner, List.of(night.night() + "'s rows")));
        return new Proposal(id, SIGN_OFF, recipe.toString(),
                "Version " + version(recipe) + " was meant to change these figures, but its rule doesn't explain all of"
                        + " the change. The team that owns the report checks them by hand. Once signed off, they are"
                        + " kept as test cases: a later version must give the same figures.",
                evidence, List.of(new Change(holders(recipe).get(holders(recipe).size() - 1), recipe.toString(),
                        Map.of("differs", signed.json()), "A person signed off " + night.night() + "'s rows.")),
                List.of(), owners, state(id, recipe.toString(), owners, false));
    }

    /**
     * Correcting history: once a recipe that differs on purpose serves, each earlier night whose live name still shows
     * the report it replaced, and for which it has a report in shadow differing only as it declares, is moved to that
     * report. The report was built once, in shadow, and compared; moving the name rebuilds nothing.
     */
    private Proposal correct(Deliveries.View view) {
        Address serving = deliveries.servingRecipe();
        if (serving == null || deliveries.differs(serving) == null) {
            return null;
        }
        Address location = deliveries.location();
        List<Move> moves = new ArrayList<>();
        List<String> evidence = new ArrayList<>();
        for (Deliveries.Night n : view.nights()) {
            Optional<Delivery> live = log.of(location, Delivery.LIVE, n.night());
            Optional<Delivery> shadow = log.of(location, Delivery.SHADOW, n.night());
            if (live.isEmpty() || shadow.isEmpty() || serving.equals(live.get().recipe())
                    || !serving.equals(shadow.get().recipe()) || n.match() == null) {
                continue;
            }
            if (!n.match().sameReport() && !n.match().asDeclared()) {
                continue;
            }
            if (n.match().sameReport()) {
                continue; // the same report: nothing to correct
            }
            moves.add(new Move(Delivery.LIVE, n.night(), shadow.get().dataset().id().toString(),
                    live.get().dataset().id().toString()));
            evidence.add(n.night() + ": " + n.match().summary());
        }
        if (moves.isEmpty()) {
            return null;
        }
        String id = "correct-" + moves.get(0).night() + "-to-" + moves.get(moves.size() - 1).night();
        String owner = deliveries.locationOwner();
        List<Owner> owners = owners(id, serving.toString(), Map.of(owner, List.of("the report's history")));
        return new Proposal(id, CORRECT, serving.toString(),
                "Version " + version(serving) + " has made these past nights' reports again in shadow, and they"
                        + " differ only where they should. Each night's live report becomes the corrected one, already"
                        + " made.",
                evidence, List.of(), moves, owners, state(id, serving.toString(), owners, false));
    }

    /** Whether the night's breach was about the trial's own report (wrong, or failing its quality), not lateness. */
    private static boolean wrong(Deliveries.Night n) {
        return n.shadow().reasons().stream().anyMatch(r -> !r.startsWith("arrived at") && !r.startsWith("nothing by"));
    }

    private Proposal publish(Address recipe, Deliveries.Trial trial, Deliveries.View view) {
        Address serving = deliveries.servingRecipe();
        String id = "publish-" + version(recipe);
        List<String> evidence = new ArrayList<>();
        int metInARow = trial.metInARow();
        if (metInARow > 0) {
            List<Deliveries.Night> matched = view.nights().subList(view.nights().size() - metInARow,
                    view.nights().size());
            Deliveries.Night last = matched.get(matched.size() - 1);
            evidence.add("met its expectation " + metInARow + " nights in a row, " + matched.get(0).night() + " to "
                    + last.night() + ", of " + trial.needed() + " needed");
            long expected = matched.stream().filter(n -> n.match() != null)
                    .mapToLong(n -> n.match().count(Differs.Kind.EXPECTED)).sum();
            long signedOff = matched.stream().filter(n -> n.match() != null)
                    .mapToLong(n -> n.match().count(Differs.Kind.SIGNED_OFF)).sum();
            evidence.add(expected + signedOff == 0
                    ? "each night it made exactly the same report as the live one, and passed the same checks"
                    : "each night its report differed from the live one only where it should: " + expected
                            + " rows explained by its rule" + (signedOff > 0 ? ", and " + signedOff
                                    + " signed off by a person" : "") + "; it passed the same checks");
            evidence.add("its latest report is " + last.shadow().dataset() + " (hash "
                    + last.shadow().hash().substring(0, 12) + "): " + String.join(", ", facts(last)));
        } else {
            evidence.add("met its expectation " + trial.needed() + " nights in a row, and then missed one");
        }
        Map<String, JsonNode> aspects = new LinkedHashMap<>(recipeAspects(recipe));
        aspects.put("visibility", F.objectNode().put("stage", "everyone"));
        Expectation live = deliveries.expectation(serving);
        if (live != null) {
            aspects.put("expectation", live.json());
        }
        List<Change> changes = List.of(
                new Change(PipelineConfig.CATALOGUE.toString(), recipe.toString(), aspects,
                        "In use for everyone: it met its expectation in shadow, and again on the night after every"
                                + " owner approved."),
                new Change(PipelineConfig.CATALOGUE.toString(), serving.toString(),
                        Map.of("visibility", F.objectNode().put("stage", "shadow")),
                        "Kept in shadow as the fallback for " + version(recipe) + "."));
        List<Owner> owners = owners(id, recipe.toString(), stepsByOwner(serving));
        return new Proposal(id, PUBLISH, recipe.toString(),
                "It has met its expectation, so it can take over. It replaces the steps of every team below, so each of"
                        + " them approves. Then it waits for one more night that meets its expectation. The report it"
                        + " made that night becomes the live one: nothing is made again.",
                evidence, changes, swap(), owners, state(id, recipe.toString(), owners, true));
    }

    private Proposal withdraw(Address recipe, Deliveries.Night night) {
        String reason = "On " + night.night() + ": " + String.join("; ", night.shadow().reasons()) + ".";
        List<String> evidence = new ArrayList<>(night.shadow().reasons().stream().map(r -> night.night() + ": " + r)
                .toList());
        if (night.match() != null) {
            evidence.add(night.night() + ": the live report is " + night.live().dataset() + ", the one on trial "
                    + night.shadow().dataset() + (night.match().sameReport() ? ", the same report"
                            : night.match().rows() != null ? "; the report " + night.match().summary()
                            : ", " + (night.match().rowsOnlyLive() + night.match().rowsOnlyShadow())
                                    + " rows differ"));
        }
        Map<String, JsonNode> aspects = new LinkedHashMap<>();
        aspects.put("lifecycle", F.objectNode().put("withdrawn", reason));
        return new Proposal("withdraw-" + version(recipe), WITHDRAW, recipe.toString(),
                "Its own report was wrong, so it is withdrawn with the evidence as its reason; the planner won't offer"
                        + " the same plan again.",
                evidence, holders(recipe).stream().map(c -> new Change(c, recipe.toString(), aspects,
                        "Withdrawn: " + reason)).toList(),
                List.of(), List.of(), "Any one person approves: withdrawing protects the report.");
    }

    /** Retiring the fallback, once every cycle has been let go. */
    private Proposal retire(Address fallback, Deliveries.Held held) {
        String id = "retire-" + version(fallback);
        Address serving = deliveries.servingRecipe();
        List<String> evidence = new ArrayList<>();
        evidence.add(version(serving) + " has made the live report since " + held.since());
        LocalDate lastLetGo = null;
        for (Fallback.Cycle c : held.cycles()) {
            evidence.add((c.cycle().equals(Cycles.DAILY) ? "any night" : runs(c.cycle(), 1)) + ": not needed since "
                    + c.letGo() + ", after " + (c.hold().clean() == 1
                    ? "a good " + runs(c.cycle(), 1) : c.hold().clean() + " good " + runs(c.cycle(), 2) + " in a row"));
            lastLetGo = lastLetGo == null || c.letGo().isAfter(lastLetGo) ? c.letGo() : lastLetGo;
        }
        String reason = "Retired: nothing has needed it since " + lastLetGo + ", when the last kind of night went"
                + " well without it.";
        List<Owner> owners = owners(id, fallback.toString(), stepsByOwner(fallback));
        return new Proposal(id, RETIRE, fallback.toString(),
                "It was kept to fall back to. Every kind of night has now gone well without it, so it can stop running"
                        + " beside " + version(serving) + ". The reports it made are kept.",
                evidence, List.of(new Change(PipelineConfig.CATALOGUE.toString(), fallback.toString(),
                        Map.of("lifecycle", F.objectNode().put("withdrawn", reason)), reason)),
                List.of(), owners, state(id, fallback.toString(), owners, false));
    }

    /** Retiring a team's staging location that nothing still running writes or reads. */
    private Proposal retire(Deliveries.Staging staging) {
        Address location = Address.parse(staging.location());
        String id = "retire-" + location.name();
        List<String> running = deliveries.running().stream().map(r -> version(r.address())).toList();
        List<String> evidence = List.of("no recipe still running (" + String.join(", ", running) + ") keeps a copy"
                + " there: what " + staging.owner() + " did is now part of a joined step, which keeps none");
        String reason = "Retired: nothing still running writes or reads it. The copies already there are kept for"
                + " as long as any others.";
        List<Owner> owners = owners(id, location.toString(), Map.of(staging.owner(), List.of(location.name())));
        return new Proposal(id, RETIRE, location.toString(),
                "Nothing still running writes or reads the copies " + staging.owner() + " kept there, so it can be"
                        + " retired.",
                evidence, List.of(new Change(PipelineConfig.CATALOGUE.toString(), location.toString(),
                        Map.of("lifecycle", F.objectNode().put("withdrawn", reason)), reason)),
                List.of(), owners, state(id, location.toString(), owners, false));
    }

    /** The teams owning {@code recipe}'s steps, each with its steps, in the order their work finishes. */
    private Map<String, List<String>> stepsByOwner(Address recipe) {
        CatalogueCopy copy = published.current();
        Recipe r = copy.catalogue().outcomes().stream().filter(x -> x.address().equals(recipe)).findFirst()
                .orElseThrow();
        Map<String, List<String>> steps = new HashMap<>();
        Map<String, Integer> last = new HashMap<>();
        for (int i = 0; i < r.steps().size(); i++) {
            Recipe.Step step = r.steps().get(i);
            String owner = Deliveries.owner(copy, step.capability());
            if (owner != null) {
                steps.computeIfAbsent(owner, k -> new ArrayList<>()).add(step.name());
                last.put(owner, i);
            }
        }
        Map<String, List<String>> out = new LinkedHashMap<>();
        last.entrySet().stream().sorted(Map.Entry.comparingByValue()).forEach(e -> out.put(e.getKey(),
                steps.get(e.getKey())));
        return out;
    }

    /** Where each owner stands on proposal {@code id}, read from the decisions by the framework. */
    private List<Owner> owners(String id, String subject, Map<String, List<String>> concerns) {
        dev.amorphic.approval.Proposal p = standingOf(id, subject, concerns);
        Approvals.Standing standing = approvals.standing(p);
        Map<String, Approvals.Given> current = new HashMap<>();
        Map<String, Approvals.Given> earlier = new HashMap<>();
        standing.given().forEach(g -> current.put(g.as() != null ? g.as() : g.by(), g));
        standing.earlier().forEach(g -> earlier.put(g.as() != null ? g.as() : g.by(), g));
        List<Owner> out = new ArrayList<>();
        concerns.forEach((owner, what) -> {
            Approvals.Given now = current.get(owner);
            Approvals.Given before = earlier.get(owner);
            out.add(new Owner(owner, what, now == null ? null : now.at(), now == null ? null : now.on(),
                    before == null ? null : before.at()));
        });
        return out;
    }

    /** Proposal {@code id} as the framework knows it, enough to read where it stands. */
    private static dev.amorphic.approval.Proposal standingOf(String id, String subject,
            Map<String, List<String>> concerns) {
        return new dev.amorphic.approval.Proposal(id, kindOf(id), Address.parse(subject), null, null,
                concerns.isEmpty() ? Approvers.anyone() : Approvers.every(concerns.entrySet().stream()
                        .map(e -> new Approvers.Owner(e.getKey(), e.getValue())).toList()),
                null, null, false);
    }

    /** A proposal as the framework knows it: its owners approve it, or anyone does where it has none. */
    private static dev.amorphic.approval.Proposal shared(Proposal p) {
        return new dev.amorphic.approval.Proposal(p.id(), p.kind(), Address.parse(p.subject()), p.why(), p.evidence(),
                p.owners().isEmpty() ? Approvers.anyone() : Approvers.every(p.owners().stream()
                        .map(o -> new Approvers.Owner(o.owner(), o.concerns())).toList()),
                p.changes().stream().map(c -> new CatalogueChange(c.catalogue(), c.entry(), c.aspects(), c.note(),
                        null, null)).toList(),
                details(p.moves(), null), CLOSES.contains(p.kind()));
    }

    /** A proposal's kind, from its id: what an approval written before the shared shape was about. */
    private static String kindOf(String id) {
        for (String kind : List.of(PUBLISH, WITHDRAW, RETIRE, SIGN_OFF, CORRECT)) {
            if (id.startsWith(kind + "-")) {
                return kind;
            }
        }
        return null;
    }

    /** What this demo keeps in a decision's details: the names moved, and what was rebuilt. */
    private static JsonNode details(List<Move> moves, String rebuilt) {
        var node = F.objectNode();
        if (moves != null && !moves.isEmpty()) {
            node.set("moves", JSON.valueToTree(moves));
        }
        if (rebuilt != null) {
            node.put("rebuilt", rebuilt);
        }
        return node.isEmpty() ? null : node;
    }

    /** A decision as this demo shows it, from the shared shape. */
    static Decision own(dev.amorphic.approval.Decision d) {
        String kind = switch (d.how()) {
            case dev.amorphic.approval.Decision.APPROVED -> APPROVAL;
            case dev.amorphic.approval.Decision.WITHDRAWN -> APPROVAL_WITHDRAWN;
            case dev.amorphic.approval.Decision.STOPPED -> WAIT_STOPPED;
            default -> d.kind();
        };
        List<Move> moves = List.of();
        String rebuilt = null;
        if (d.details() != null) {
            try {
                if (d.details().has("moves")) {
                    moves = List.of(JSON.treeToValue(d.details().get("moves"), Move[].class));
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't read the names moved by a decision", e);
            }
            rebuilt = d.details().path("rebuilt").asText(null);
        }
        return new Decision(d.at(), d.by(), kind, d.proposal(), d.subject() == null ? null : d.subject().toString(),
                d.on(), d.why(), d.evidence(), d.changes(), moves, rebuilt,
                d.by().equals(d.as()) ? null : d.as());
    }

    /** A decision written before the shared shape, in it: approvals are each owner's, for themselves. */
    static dev.amorphic.approval.Decision older(JsonNode line) {
        Decision d;
        try {
            d = JSON.treeToValue(line, Decision.class);
        } catch (IOException e) {
            throw new UncheckedIOException("can't read a decision written before " + dev.amorphic.approval.Decision.SCHEMA,
                    e);
        }
        String how = switch (d.kind()) {
            case APPROVAL -> dev.amorphic.approval.Decision.APPROVED;
            case APPROVAL_WITHDRAWN -> dev.amorphic.approval.Decision.WITHDRAWN;
            case WAIT_STOPPED -> dev.amorphic.approval.Decision.STOPPED;
            case FALL_BACK -> dev.amorphic.approval.Decision.BY_HAND;
            default -> dev.amorphic.approval.Decision.MADE;
        };
        boolean approval = how.equals(dev.amorphic.approval.Decision.APPROVED)
                || how.equals(dev.amorphic.approval.Decision.WITHDRAWN);
        boolean asked = approval || how.equals(dev.amorphic.approval.Decision.STOPPED);
        return new dev.amorphic.approval.Decision(dev.amorphic.approval.Decision.SCHEMA, d.at(), d.night(), d.by(),
                approval ? d.by() : null, how, d.proposal(), asked ? kindOf(d.proposal()) : d.kind(),
                d.subject() == null ? null : Address.parse(d.subject()), d.why(), d.evidence(), d.changes(),
                details(d.moves(), d.rebuilt()), !asked && CLOSES.contains(d.kind()));
    }

    private String state(String id, String subject, List<Owner> owners, boolean waits) {
        List<String> waiting = owners.stream().filter(o -> o.approved() == null).map(Owner::owner).toList();
        if (waiting.isEmpty()) {
            return waits ? "Approved by all " + count(owners.size()) + " owners: it takes over after the next night's"
                    + " run, the first after " + waitNight(owners) + ", if that run meets its expectation."
                    : "Approved by every owner.";
        }
        String stopped = approvals.round(standingOf(id, subject, Map.of())).stream()
                .filter(d -> d.how().equals(dev.amorphic.approval.Decision.STOPPED)).map(dev.amorphic.approval.Decision::on)
                .reduce((a, b) -> b).map(n -> " The night of " + n + " didn't meet its expectation. The approvals were"
                        + " given before that, so each owner is asked again.").orElse("");
        return "Waiting for " + and(waiting) + " to approve." + stopped;
    }

    /** The night the last approval was given on: the wait ends with the first night after it. */
    private static String waitNight(List<Owner> owners) {
        return owners.stream().map(Owner::night).filter(n -> n != null).max(String::compareTo).orElse(null);
    }

    /**
     * Approves proposal {@code id} as {@code by}. A proposal with owners is approved by each of them in turn (refused
     * for anyone else, or twice); once the last has, a retirement is made, and a publication waits for the next
     * night. One without owners is made on this approval. Refused if the governor no longer proposes it.
     */
    public synchronized Outcome approve(String id, String by) {
        return approve(id, by, by);
    }

    /** As {@link #approve(String, String)}, where {@code by} answers for the owner {@code as}: the record names both. */
    public synchronized Outcome approve(String id, String by, String as) {
        Optional<Proposal> found = proposals().stream().filter(x -> x.id().equals(id)).findFirst();
        if (found.isEmpty()) {
            return Outcome.refused("nothing proposed as " + id + " now; ./demo propose says what is");
        }
        Proposal p = found.get();
        String night = latestNight();
        if (p.owners().isEmpty()) {
            return apply(p, by, by, night, p.why(), p.evidence());
        }
        Optional<Owner> owner = p.owners().stream().filter(o -> o.owner().equals(as)).findFirst();
        if (owner.isEmpty()) {
            return Outcome.refused(id + " is approved by the owners it concerns, " + and(names(p.owners()))
                    + ": approve as one of them (./demo approve " + id + " --as <owner>)");
        }
        if (owner.get().approved() != null) {
            return Outcome.refused(as + " has already approved " + id);
        }
        List<String> left = p.owners().stream().filter(o -> o.approved() == null && !o.owner().equals(as))
                .map(Owner::owner).toList();
        String why = "It owns " + and(owner.get().concerns()) + "."
                + (left.isEmpty() && p.kind().equals(PUBLISH) ? " Every owner has approved, so it takes over after the"
                        + " next night's run, if that run meets its expectation."
                        : left.isEmpty() ? "" : " Still to approve: " + and(left) + ".");
        Approvals.Answer answer = approvals.on(night).approve(id, List.of(shared(p)), by, as, why);
        if (answer instanceof Approvals.Answer.Refused refused) {
            return Outcome.refused(refused.why());
        }
        Decision approval = own(switch (answer) {
            case Approvals.Answer.Waiting w -> w.recorded();
            case Approvals.Answer.Complete c -> c.recorded();
            default -> throw new IllegalStateException("an approval came to " + answer);
        });
        if (!left.isEmpty() || p.kind().equals(PUBLISH)) {
            return new Outcome(List.of(approval), null);
        }
        List<Map<String, Object>> cases = p.kind().equals(SIGN_OFF) || p.kind().equals(CORRECT) ? cases(p) : List.of();
        Outcome made = apply(p, GOVERNOR, approvers(p), night, p.why(), p.evidence());
        if (made.refused() == null) {
            regressions(cases);
        }
        List<Decision> both = new ArrayList<>(List.of(approval));
        both.addAll(made.decisions());
        return new Outcome(both, made.refused());
    }

    /** The owners who approve {@code p}, and who answered for them if they didn't themselves. */
    private String approvers(Proposal p) {
        return and(names(p.owners())) + answeredFor(p);
    }

    private String answeredFor(Proposal p) {
        List<String> others = approvals.standing(shared(p)).given().stream()
                .filter(g -> g.as() != null && !g.as().equals(g.by())).map(Approvals.Given::by).distinct().toList();
        return others.isEmpty() ? "" : " (" + and(others) + " answered for them)";
    }

    /**
     * Withdraws {@code by}'s approval of proposal {@code id}, for {@code why}: the proposal no longer has every owner's
     * approval, so a wait in progress stops. Refused if {@code by} hasn't approved it.
     */
    public synchronized Outcome withdrawApproval(String id, String by, String why) {
        Optional<Proposal> found = proposals().stream().filter(x -> x.id().equals(id)).findFirst();
        Optional<Owner> owner = found.flatMap(p -> p.owners().stream().filter(o -> o.owner().equals(by)).findFirst());
        if (owner.isEmpty() || owner.get().approved() == null) {
            return Outcome.refused(by + " hasn't approved " + id + ", so has nothing to withdraw");
        }
        boolean waiting = found.get().approvedByAll();
        String cause = why == null || why.isBlank() ? "No cause given." : sentence(why);
        Approvals.Answer answer = approvals.on(latestNight()).withdraw(id, List.of(shared(found.get())), by, by,
                cause + (waiting ? " It doesn't go ahead until " + by + " approves again." : ""),
                List.of("approved at " + owner.get().approved().toString().substring(0, 16).replace('T', ' ')
                        + ", on the evidence up to " + owner.get().night()));
        if (answer instanceof Approvals.Answer.Waiting w) {
            return new Outcome(List.of(own(w.recorded())), null);
        }
        return Outcome.refused(((Approvals.Answer.Refused) answer).why());
    }

    /**
     * After night {@code night}'s run: a publication approved by every owner, waiting for a night after the last
     * approval, is made if that night met its expectation, and its wait stops if the night was breached.
     */
    public synchronized List<Decision> afterNight(String night) {
        Optional<Proposal> waiting = proposals().stream().filter(p -> p.kind().equals(PUBLISH))
                .filter(Proposal::approvedByAll).findFirst();
        if (waiting.isEmpty()) {
            return List.of();
        }
        Proposal p = waiting.get();
        String after = waitNight(p.owners());
        if (after != null && night.compareTo(after) <= 0) {
            return List.of();
        }
        Optional<Deliveries.Night> n = deliveries.view(null).nights().stream().filter(x -> x.night().equals(night))
                .findFirst();
        if (n.isEmpty() || n.get().shadow() == null) {
            return List.of();
        }
        Deliveries.Side shadow = n.get().shadow();
        String owners = approvers(p);
        if ("met".equals(shadow.state())) {
            List<String> evidence = new ArrayList<>();
            Map<String, List<String>> byNight = new java.util.TreeMap<>();
            p.owners().forEach(o -> byNight.computeIfAbsent(o.night(), k -> new ArrayList<>()).add(o.owner()));
            evidence.add("approved by " + and(byNight.entrySet().stream().map(e -> and(e.getValue())
                    + " on the evidence up to " + e.getKey()).toList()) + answeredFor(p));
            evidence.add("on " + night + ", the night after the last approval, it made " + shadow.dataset()
                    + ": " + (n.get().match() == null || n.get().match().sameReport()
                            ? "exactly the same report as the live one"
                            : "a report that " + n.get().match().summary()) + "; it passed the same checks");
            return apply(p, GOVERNOR, owners + ", then the night after", night,
                    "Approved by all " + count(p.owners().size()) + " owners, and " + night + "'s run met its"
                            + " expectation.",
                    evidence).decisions();
        }
        if ("breached".equals(shadow.state())) {
            return List.of(own(approvals.on(night).stopped(shared(p),
                    night + "'s run didn't meet its expectation. The approvals were given before that, so each owner"
                            + " is asked again.",
                    shadow.reasons().stream().map(r -> night + ": " + r).toList())));
        }
        return List.of();
    }

    /**
     * The fallback held in shadow, if one is: since the recipe replacing it was published, each night that recipe
     * delivered on time, met its expectation and matched the fallback's report is a clean run of each cycle the night
     * belongs to; the fallback's own expectation says how many each cycle needs.
     */
    Deliveries.Held held(Deliveries.View view) {
        Deliveries.Trial trial = view.trial();
        if (trial == null || !"fallback".equals(trial.role())) {
            return null;
        }
        Address serving = deliveries.servingRecipe();
        String since = decisions().stream().filter(d -> d.kind().equals(PUBLISH)
                && serving.toString().equals(d.subject()))
                .map(Decision::night).reduce((a, b) -> b).orElse(null);
        List<Fallback.Run> runs = view.nights().stream()
                .filter(n -> since == null || n.night().compareTo(since) > 0)
                .filter(n -> n.live() != null && (n.live().recipe() == null || serving.toString().equals(n.live().recipe())))
                .filter(n -> "met".equals(n.live().state()) || "breached".equals(n.live().state()))
                .map(n -> new Fallback.Run(LocalDate.parse(n.night()), "met".equals(n.live().state())
                        && (n.shadow() == null || "met".equals(n.shadow().state()))))
                .toList();
        Expectation expectation = deliveries.expectation(Address.parse(trial.recipe()));
        if (expectation == null || expectation.fallback() == null) {
            return new Deliveries.Held(trial.recipe(), since, List.of(), false);
        }
        return new Deliveries.Held(trial.recipe(), since, expectation.fallback().judge(runs),
                expectation.fallback().released(runs));
    }

    /**
     * Whether the fallback runs on {@code night}: it does while any cycle the night belongs to is still held, and when
     * nothing is held per cycle at all.
     */
    public synchronized boolean holdsFallback(String night) {
        Deliveries.Held h = held(deliveries.view(null));
        if (h == null || h.cycles().isEmpty()) {
            return true;
        }
        Set<String> cycles = Cycles.of(LocalDate.parse(night));
        return h.cycles().stream().anyMatch(c -> cycles.contains(c.cycle()) && !c.released());
    }

    /** The location's inventory, with the fallback held. */
    public synchronized Deliveries.Inventory inventory() {
        published.check();
        workshop.check();
        return deliveries.inventory().withFallback(held(deliveries.view(null)));
    }

    /** The catalogues holding an entry for {@code recipe}: the workshop, and the published one once it has been there. */
    private List<String> holders(Address recipe) {
        List<String> out = new ArrayList<>();
        if (workshop.current().entries().stream().anyMatch(e -> e.address().equals(recipe))) {
            out.add(PipelineConfig.WORKSHOP.toString());
        }
        if (published.current().entries().stream().anyMatch(e -> e.address().equals(recipe))) {
            out.add(PipelineConfig.CATALOGUE.toString());
        }
        return out;
    }

    /** Live shows shadow's latest report, and shadow live's: both already made. */
    private List<Move> swap() {
        List<Move> moves = new ArrayList<>();
        Address location = deliveries.location();
        Optional<Delivery> live = log.shows(location, Delivery.LIVE);
        Optional<Delivery> shadow = log.shows(location, Delivery.SHADOW);
        if (live.isPresent() && shadow.isPresent()) {
            moves.add(new Move(Delivery.LIVE, shadow.get().cycle(), shadow.get().dataset().id().toString(),
                    live.get().dataset().id().toString()));
            moves.add(new Move(Delivery.SHADOW, live.get().cycle(), live.get().dataset().id().toString(),
                    shadow.get().dataset().id().toString()));
        }
        return moves;
    }

    private Map<String, JsonNode> recipeAspects(Address recipe) {
        Map<String, JsonNode> out = new LinkedHashMap<>();
        for (FileCatalogue c : List.of(workshop, published)) {
            for (Entry e : c.current().entries()) {
                if (e.address().equals(recipe)) {
                    e.aspects().forEach((name, aspect) -> {
                        if (RECIPE_ASPECTS.contains(name)) {
                            out.put(name, aspect.body());
                        }
                    });
                }
            }
        }
        return out;
    }

    /**
     * Falls back, as {@code by}, for {@code why}: the recipe serving goes back into shadow, the one held there as the
     * fallback serves again, and the live name shows the fallback's latest report at once. Allowed without a proposal.
     */
    public synchronized Outcome fallBack(String by, String why) {
        published.check();
        workshop.check();
        Deliveries.View view = deliveries.view(null);
        Deliveries.Trial heldInShadow = view.trial();
        if (heldInShadow == null || !"fallback".equals(heldInShadow.role())) {
            return Outcome.refused("there is nothing to fall back to: no older recipe is kept in shadow");
        }
        Address serving = deliveries.servingRecipe();
        Address fallback = Address.parse(heldInShadow.recipe());
        Expectation trial = trialExpectation(serving);
        Map<String, JsonNode> back = new LinkedHashMap<>();
        back.put("visibility", F.objectNode().put("stage", "shadow"));
        if (trial != null) {
            back.put("expectation", trial.json());
        }
        List<Change> changes = List.of(
                new Change(PipelineConfig.CATALOGUE.toString(), fallback.toString(),
                        Map.of("visibility", F.objectNode().put("stage", "everyone")),
                        "In use again: " + by + " fell back to it."),
                new Change(PipelineConfig.CATALOGUE.toString(), serving.toString(), back,
                        "Back in shadow: " + by + " fell back from it, so it has to meet its expectation again."));
        String reason = why == null || why.isBlank() ? "No reason was given." : sentence(why);
        return apply(null, FALL_BACK, serving.toString(), by, by, latestNight(), reason,
                List.of("the live report was " + view.shows().stream().filter(s -> s.environment().equals("live"))
                        .map(Deliveries.Shows::dataset).findFirst().orElse("nothing")),
                changes, swap());
    }

    /** The trial expectation {@code recipe} had in the workshop, to earn its way back: its match and policies. */
    private Expectation trialExpectation(Address recipe) {
        return workshop.current().entries().stream().filter(e -> e.address().equals(recipe))
                .filter(e -> e.aspects().containsKey("expectation"))
                .map(e -> Expectation.read(e.aspects().get("expectation").body())).reduce((a, b) -> b).orElse(null);
    }

    /** Carries out proposal {@code p}, approved by {@code approvedBy}, recording it as made by {@code by}. */
    private Outcome apply(Proposal p, String by, String approvedBy, String night, String why, List<String> evidence) {
        return apply(p, p.kind(), p.subject(), by, approvedBy, night, why, evidence, p.changes(), p.moves());
    }

    /**
     * Makes the catalogue changes and moves the names, then records it: as proposal {@code p} made, or, where there is
     * no proposal, as a change by hand.
     */
    private Outcome apply(Proposal p, String kind, String subject, String by, String approvedBy, String night,
            String why, List<String> evidence, List<Change> changes, List<Move> moves) {
        List<String> made = new ArrayList<>();
        for (Change c : changes) {
            FileCatalogue to = c.catalogue().equals(PipelineConfig.WORKSHOP.toString()) ? workshop : published;
            switch (to.append(GOVERNOR, Address.parse(c.entry()), c.aspects(),
                    c.note() + " Approved by " + approvedBy + ".")) {
                case FileCatalogue.Added a -> made.add(c.catalogue() + " change " + a.position() + ": " + c.entry()
                        + ", " + String.join(" and ", c.aspects().keySet()));
                case FileCatalogue.Refused r -> {
                    return Outcome.refused(c.catalogue() + " refused the change to " + c.entry() + ": " + r.reason()
                            + (made.isEmpty() ? "" : " (made before it: " + String.join("; ", made) + ")"));
                }
            }
        }
        Address location = deliveries.location();
        for (Move m : moves) {
            log.deliveries().stream().filter(d -> d.dataset().id().toString().equals(m.dataset())).findFirst()
                    .ifPresent(d -> log.append(new Delivery(location, m.environment(), d.cycle(), d.dataset(),
                            d.recipe(), d.run(), d.at(), d.quality())));
        }
        JsonNode details = details(moves, moves.isEmpty() ? "nothing" : "nothing: these reports were already made");
        Approvals on = approvals.on(night);
        return new Outcome(List.of(own(p != null ? on.made(shared(p), by, why, evidence, made, details)
                : on.byHand(by, kind, Address.parse(subject), why, evidence, made, details, CLOSES.contains(kind)))),
                null);
    }

    /** The rows a person signed off join the regression cases: one line each, beside the decisions. */
    private void regressions(List<Map<String, Object>> rows) {
        if (file == null || rows.isEmpty()) {
            return;
        }
        Path cases = file.resolveSibling("regressions.jsonl");
        // A row already a case (signed off, then corrected) is kept once.
        Set<String> held = new java.util.HashSet<>();
        regressions().forEach(c -> held.add(c.get("night") + "|" + c.get("row") + "|" + c.get("recipe")));
        try {
            StringBuilder lines = new StringBuilder();
            for (Map<String, Object> row : rows) {
                if (held.add(row.get("night") + "|" + row.get("row") + "|" + row.get("recipe"))) {
                    lines.append(JSON.writeValueAsString(row)).append('\n');
                }
            }
            Files.writeString(cases, lines, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("can't record the regression cases in " + cases, e);
        }
    }

    /**
     * The regression cases a sign-off or a correction adds, read before it is made: each row that differed on the
     * nights it concerns, with what the old recipe made and what the new one makes, and how the difference was
     * explained. A later version must make the same figures from the same night's orders.
     */
    private List<Map<String, Object>> cases(Proposal p) {
        Set<String> nights = new java.util.HashSet<>();
        p.moves().forEach(m -> nights.add(m.night()));
        if (p.kind().equals(SIGN_OFF)) {
            nights.add(p.id().substring(p.id().length() - 10));
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Deliveries.Night n : deliveries.view(null).nights()) {
            if (!nights.contains(n.night()) || n.match() == null || n.match().rows() == null) {
                continue;
            }
            for (Differs.Row r : n.match().rows()) {
                Map<String, Object> c = new java.util.LinkedHashMap<>();
                c.put("night", n.night());
                c.put("row", r.key());
                c.put("recipe", n.match().newer());
                c.put("was", r.was());
                c.put("now", r.now());
                c.put("explained", p.kind().equals(SIGN_OFF) && r.kind() == Differs.Kind.TO_SIGN_OFF
                        ? "signed off" : r.kind().word());
                c.put("why", r.why());
                c.put("proposal", p.id());
                out.add(c);
            }
        }
        return out;
    }

    /** The regression cases recorded, oldest first. */
    public List<Map<String, Object>> regressions() {
        if (file == null || !Files.exists(file.resolveSibling("regressions.jsonl"))) {
            return List.of();
        }
        try {
            List<Map<String, Object>> out = new ArrayList<>();
            for (String line : Files.readAllLines(file.resolveSibling("regressions.jsonl"))) {
                if (!line.isBlank()) {
                    out.add(JSON.readValue(line, new com.fasterxml.jackson.core.type.TypeReference<>() {}));
                }
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Every decision recorded, oldest first. */
    public synchronized List<Decision> decisions() {
        return decisions.all().stream().map(Governance::own).toList();
    }

    private String latestNight() {
        List<Deliveries.Night> nights = deliveries.view(null).nights();
        return nights.isEmpty() ? null : nights.get(nights.size() - 1).night();
    }

    private List<String> facts(Deliveries.Night night) {
        Address location = deliveries.location();
        return log.of(location, Delivery.SHADOW, night.night()).map(d -> Deliveries.facts(d.quality()))
                .orElse(List.of());
    }

    private static String version(Address a) {
        return a.version().orElseThrow().toString();
    }

    private static List<String> names(List<Owner> owners) {
        return owners.stream().map(Owner::owner).toList();
    }

    private static String runs(String cycle, int n) {
        String one = switch (cycle) {
            case Cycles.DAILY -> "night";
            case Cycles.WEEKLY -> "Sunday";
            case Cycles.MONTH_END -> "month end";
            default -> "quarter end";
        };
        return n == 1 ? one : one + "s";
    }

    /** {@code text} as a sentence: a capital first, a full stop last. */
    static String sentence(String text) {
        String t = text.strip();
        t = Character.toUpperCase(t.charAt(0)) + t.substring(1);
        return t.endsWith(".") || t.endsWith("!") || t.endsWith("?") ? t : t + ".";
    }

    static String and(List<String> words) {
        if (words.size() <= 1) {
            return String.join("", words);
        }
        return String.join(", ", words.subList(0, words.size() - 1)) + " and " + words.get(words.size() - 1);
    }

    private static String count(int n) {
        List<String> words = List.of("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten");
        return n < words.size() ? words.get(n) : Integer.toString(n);
    }
}
