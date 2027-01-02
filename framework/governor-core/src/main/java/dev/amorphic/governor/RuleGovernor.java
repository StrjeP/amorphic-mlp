package dev.amorphic.governor;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Version;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.CatalogueChange;
import dev.amorphic.approval.InAdvance;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.catalogue.PlannedRecipes;
import dev.amorphic.composer.Recipe;
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.InventorySnapshot;
import dev.amorphic.inventory.RoutingView;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Applies the rule table to what the inventory observes and proposes the next address table. Once no version needs
 * moving, it looks at the recipes the planner made in the workshop and proposes widening one to shadow, or publishing
 * it (spec 05, section 41), and then at any specification that nothing running needs (section 55). Proposals are held in
 * memory until a human approves one; nothing is persisted.
 *
 * <p>It works towards what a person asked for, if that is in the record of decisions ({@link Decision#INSTRUCTION}): the
 * versions that fit it are brought in, and those that don't are let go. Otherwise it brings in what is newer.
 *
 * <p>A human may approve a whole move at once: a version answering some customers, then more, then everyone. It is an
 * approval in advance ({@link InAdvance}), kept in the record of decisions, for that version in that place, by the rules
 * as they were. {@link #carryOn} makes each step when its evidence is in, and ends the approval as soon as anything
 * isn't as it was when it was given.
 */
public final class RuleGovernor implements Governor {

    /** The kind of an approval in advance, in the record: a version taking over, all the way. */
    private static final String TAKE_OVER = "take-over";

    private final Inventory inventory;
    private final Supplier<CatalogueView> catalogue;
    private final Supplier<RuleTable> rules;
    private final TableSink sink;
    private final CatalogueSink catalogueSink;
    private volatile DecisionLog decisions;
    private final Clock clock;
    private final Map<String, Proposal> pending = new ConcurrentHashMap<>();
    /** What each pending proposal of a whole move rests on, as it was when a human was shown it. */
    private final Map<String, String> needed = new ConcurrentHashMap<>();

    /** A governor of versions only: it knows nothing of where catalogue entries came from, and writes no catalogue. */
    public RuleGovernor(Inventory inventory, Supplier<Catalogue> catalogue, Supplier<RuleTable> rules, TableSink sink,
            Clock clock) {
        this(inventory, () -> CatalogueView.unknown(catalogue.get()), rules, sink, null, clock);
    }

    /**
     * @param catalogue     the listing as the reader has it, with where each entry came from (the workshop or not)
     * @param catalogueSink where an approved catalogue change is appended, or null if this governor writes none
     */
    public RuleGovernor(Inventory inventory, Supplier<CatalogueView> catalogue, Supplier<RuleTable> rules,
            TableSink sink, CatalogueSink catalogueSink, Clock clock) {
        this.inventory = inventory;
        this.catalogue = catalogue;
        this.rules = rules;
        this.sink = sink;
        this.catalogueSink = catalogueSink;
        this.clock = clock;
    }

    @Override
    public ProposeResult propose(Duration timeout) {
        InventorySnapshot snapshot;
        switch (inventory.observe(timeout)) {
            case Inventory.Unavailable u -> {
                return new Unavailable("inventory unavailable: " + u.reason());
            }
            case Inventory.Observed o -> snapshot = o.snapshot();
        }
        if (!snapshot.ready()) {
            // After any move the inventory has to rebuild its picture first.
            return new Waiting(snapshot.notReadyBecause());
        }
        RuleTable table;
        CatalogueView view;
        Catalogue cat;
        try {
            table = rules.get();
            view = catalogue.get();
            cat = view.catalogue();
        } catch (Exception e) {
            return new Unavailable(e.getMessage());
        }
        pending.values().removeIf(p -> p.basedOnGeneration() != snapshot.generation());
        needed.keySet().retainAll(pending.keySet());

        List<RoutingView.Role> current = roles(snapshot);
        Set<String> capabilities = new LinkedHashSet<>();
        for (RoutingView.Role r : current) {
            if (!Tables.HUMAN_ONLY.contains(r.capability()) && "capability".equals(cat.kind(r.capability()))) {
                capabilities.add(r.capability());
            }
        }
        List<String> looked = new ArrayList<>();
        for (String capability : capabilities) {
            Decision asked = askedFor(capability).orElse(null);
            State s = new State(capability, current, cat, snapshot, asked);
            for (RuleTable.Rule rule : table.rules()) {
                if (!s.matches(rule)) {
                    continue;
                }
                if (rule.when().equals("coming-in-misses-newest") && s.newestNotShownYet()) {
                    return new Waiting(s.missesNewest());
                }
                if (rule.propose().equals("hold")) {
                    return new Holding(rule.id(), rule.why(), switch (rule.when()) {
                        case "coming-in-misses-newest" -> s.missesNewest();
                        case "coming-in-deprecated" -> s.deprecatedComingIn();
                        default -> Stream.concat(s.mismatchDetails().stream(), s.notCovered().stream()).toList();
                    });
                }
                Optional<String> gateShortfall = s.gateShortfall(rule);
                if (gateShortfall.isPresent()) {
                    return new Waiting(List.of(gateShortfall.get()));
                }
                Optional<List<RoutingView.Role>> next = s.apply(rule);
                if (next.isEmpty()) {
                    return new NoChange("rule " + rule.id() + " matched, but the catalogue has nothing to propose");
                }
                Tables.guardHumanOnly(current, next.get());
                Proposal p = new Proposal("g" + snapshot.generation() + "-" + rule.id(), clock.instant(),
                        snapshot.generation(), capability, rule.id(), rule.why(), s.gateText(rule),
                        snapshot.evidence(), Tables.render(current), Tables.render(next.get()), next.get(),
                        RuleTable.NEEDS_REBUILD.contains(rule.propose()), s.mismatchDetails(), null,
                        wholeMove(table, rule, cat, capability, next.get()), s.inAnswerTo());
                pending.put(p.id(), p);
                if (p.wholeMove() != null) {
                    needed.put(p.id(), needs(table, canary(next.get(), capability).orElseThrow()));
                }
                return new Proposed(p);
            }
            looked.add(capability + ": " + s.describe());
        }
        return recipes(snapshot, current, view, table, looked)
                .or(() -> specs(snapshot, current, view, table, capabilities))
                .orElseGet(() -> new NoChange("there is no move to make. " + String.join("; ", looked)));
    }

    private Optional<Decision> askedFor(String capability) {
        return decisions == null ? Optional.empty() : decisions.askedFor(capability);
    }

    /** The first deprecated specification that nothing running needs, and the rule that proposes withdrawing it. */
    private Optional<ProposeResult> specs(InventorySnapshot snapshot, List<RoutingView.Role> current, CatalogueView view,
            RuleTable table, Set<String> capabilities) {
        Optional<RuleTable.Rule> rule = table.rules().stream().filter(r -> r.when().equals(RuleTable.SPEC_NOT_NEEDED)).findFirst();
        if (rule.isEmpty() || view.state() == null) {
            return Optional.empty();
        }
        for (String capability : capabilities) {
            Optional<Catalogue.Spec> spec = notNeeded(view.catalogue(), capability, snapshot);
            if (spec.isEmpty()) {
                continue;
            }
            String id = "g" + snapshot.generation() + "-" + rule.get().id();
            String address = spec.get().address().toString();
            CatalogueChange change = new CatalogueChange(view.state().address(), address,
                    Map.of("lifecycle", dev.amorphic.inventory.Json.MAPPER.createObjectNode()
                            .put("withdrawn", "Nothing that runs needs it. Use " + spec.get().deprecated().use() + " instead.")),
                    "Withdrawn: governor proposal " + id + " (rule " + rule.get().id() + "), approved.", DEPRECATED,
                    "withdraw " + address + ", so that nothing built for it may be used any more");
            String live = Tables.render(current);
            List<String> running = running(snapshot, capability).stream().map(Address::toString).toList();
            Proposal p = new Proposal(id, clock.instant(), snapshot.generation(), capability, rule.get().id(),
                    rule.get().why(), "what runs now meets " + spec.get().deprecated().use() + ": " + String.join(", ", running),
                    snapshot.evidence(), live, live, current, false, List.of(), change, null, null);
            pending.put(p.id(), p);
            return Optional.of(new Proposed(p));
        }
        return Optional.empty();
    }

    /** What an approved change expects of a specification: that it is still deprecated, and no more. */
    private static final String DEPRECATED = "deprecated";

    /**
     * A specification of {@code capability} that may be withdrawn: it is deprecated, nothing that runs was built for it, and
     * all that runs has been shown to meet one that isn't.
     */
    private static Optional<Catalogue.Spec> notNeeded(Catalogue cat, String capability, InventorySnapshot snapshot) {
        List<Catalogue.Spec> specs = cat.capabilities().get(capability).specs();
        Set<Address> running = running(snapshot, capability);
        Map<Address, Set<Address>> met = snapshot.met();
        Set<Address> inUse = specs.stream().filter(s -> s.deprecated() == null && !s.isWithdrawn())
                .map(Catalogue.Spec::address).collect(java.util.stream.Collectors.toSet());
        if (running.isEmpty() || !running.stream().allMatch(v -> met.getOrDefault(v, Set.of()).stream().anyMatch(inUse::contains))) {
            return Optional.empty();
        }
        return specs.stream().filter(s -> s.deprecated() != null && !s.isWithdrawn())
                .filter(s -> running.stream().noneMatch(v -> CatalogueLog.bare(v).equals(s.address()))).findFirst();
    }

    private static Set<Address> running(InventorySnapshot snapshot, String capability) {
        return snapshot.available().stream().filter(v -> v.name().equals(capability))
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * The recipes the planner made in the workshop, each newer than the recipe serving its outcome: the first rule
     * about recipes that matches one of them (spec 05, section 41).
     */
    private Optional<ProposeResult> recipes(InventorySnapshot snapshot, List<RoutingView.Role> current,
            CatalogueView view, RuleTable table, List<String> looked) {
        Catalogue cat = view.catalogue();
        for (Recipe r : cat.outcomes()) {
            String workshop = view.from().get(r.address().toString());
            if (workshop == null || r.plan() == null) {
                continue;
            }
            Optional<Recipe> serving = cat.outcomes().stream()
                    .filter(o -> o.address().name().equals(r.address().name())
                            && !view.from().containsKey(o.address().toString()) && forEveryone(o.visibility()))
                    .max((a, b) -> a.address().version().orElseThrow().compareTo(b.address().version().orElseThrow()));
            if (serving.isEmpty()
                    || !r.address().version().orElseThrow().isNewerThan(serving.get().address().version().orElseThrow())) {
                continue;
            }
            RecipeState rs = new RecipeState(r, serving.get(), workshop,
                    view.state() == null ? null : view.state().address(), snapshot.evidence());
            for (RuleTable.Rule rule : table.rules()) {
                if (!RuleTable.RECIPE_SITUATIONS.contains(rule.when()) || !rs.matches(rule)) {
                    continue;
                }
                if (rule.propose().equals("hold")) {
                    return Optional.of(new Holding(rule.id(), rule.why(), rs.details()));
                }
                Optional<String> shortfall = rs.gateShortfall(rule);
                if (shortfall.isPresent()) {
                    return Optional.of(new Waiting(List.of(shortfall.get())));
                }
                String id = "g" + snapshot.generation() + "-" + rule.id() + "-" + r.address().name();
                Optional<CatalogueChange> change = rs.change(rule, id);
                if (change.isEmpty()) {
                    return Optional.of(new NoChange("rule " + rule.id() + " matched " + r.address()
                            + ", but there is nowhere to write the change (the published catalogue's name isn't known)"));
                }
                String table1 = Tables.render(current);
                Proposal p = new Proposal(id, clock.instant(), snapshot.generation(), r.address().toString(), rule.id(),
                        rule.why(), rs.gateText(rule), snapshot.evidence(), table1, table1, current, false,
                        rs.details(), change.get(), null, null);
                pending.put(p.id(), p);
                return Optional.of(new Proposed(p));
            }
            looked.add(r.address() + " is in " + workshop + ", at stage " + rs.stage().name().toLowerCase(Locale.ROOT));
        }
        return Optional.empty();
    }

    private static boolean forEveryone(Visibility v) {
        return v == null || v.stage() == Visibility.Stage.EVERYONE && v.callers().isEmpty();
    }

    /** One workshop recipe, the recipe serving its outcome, and the evidence comparing them. */
    private record RecipeState(Recipe recipe, Recipe serving, String workshop, String published, EvidenceView evidence) {

        Visibility.Stage stage() {
            return recipe.visibility() == null ? Visibility.Stage.EVERYONE : recipe.visibility().stage();
        }

        /** The outcome evidence counting the served recipe's results against this one's. */
        Optional<EvidenceView.Outcome> compared() {
            return evidence.outcomes().stream().filter(o -> recipe.address().toString().equals(o.against()))
                    .findFirst();
        }

        boolean matches(RuleTable.Rule rule) {
            return switch (rule.when()) {
                case "recipe-mismatch" -> compared().map(o -> o.mismatches() > 0).orElse(false);
                case "recipe-costlier" -> stage() == Visibility.Stage.SHADOW
                        && compared().map(o -> o.cost() != null && o.cost().againstCostsMore()).orElse(false);
                case "recipe-private" -> stage() == Visibility.Stage.PRIVATE;
                case "recipe-shadow" -> stage() == Visibility.Stage.SHADOW;
                default -> false;
            };
        }

        Optional<String> gateShortfall(RuleTable.Rule rule) {
            if (rule.gate() == null) {
                return Optional.empty();
            }
            long matched = compared().map(EvidenceView.Outcome::matches).orElse(0L);
            return matched >= rule.gate() ? Optional.empty()
                    : Optional.of(rule.gate() + " results from " + recipe.address() + " have to match "
                            + serving.address() + "'s, with none differing, before the next move. So far " + matched
                            + " have (rule " + rule.id() + ")");
        }

        String gateText(RuleTable.Rule rule) {
            if (rule.gate() == null) {
                return null;
            }
            long matched = compared().map(EvidenceView.Outcome::matches).orElse(0L);
            return matched + " results from " + recipe.address() + " matched " + serving.address()
                    + "'s, and none differed (" + rule.gate() + " are needed)" + cost().map(c -> "; " + c).orElse("");
        }

        /** What a run of this recipe cost against the served one, once both have answered. */
        Optional<String> cost() {
            return compared().map(EvidenceView.Outcome::cost).filter(c -> c.served() != null && c.against() != null)
                    .map(c -> recipe.address() + " made " + c.against().describe() + ", " + serving.address() + " "
                            + c.served().describe());
        }

        List<String> details() {
            List<String> out = new ArrayList<>();
            cost().ifPresent(out::add);
            compared().filter(o -> o.mismatches() > 0).ifPresent(o -> out.add(o.describe()
                    + ": the shadow's result differed in " + o.mismatches() + " of " + o.total()
                    + (o.lastMismatch() == null ? "" : "; the last time, " + o.lastMismatch().served() + " was served and the shadow gave "
                            + o.lastMismatch().shadow())));
            return out;
        }

        Optional<CatalogueChange> change(RuleTable.Rule rule, String proposalId) {
            var json = dev.amorphic.inventory.Json.MAPPER;
            return switch (rule.propose()) {
                case "widen-to-shadow" -> Optional.of(new CatalogueChange(workshop, recipe.address().toString(),
                        Map.of("visibility", json.createObjectNode().put("stage", "shadow")),
                        "Widened to shadow: governor proposal " + proposalId + " (rule " + rule.id() + "), approved.",
                        "private", "run " + recipe.address() + " beside " + serving.address()
                                + " on every request, and only compare it (it moves to stage shadow in " + workshop + ")"));
                case "publish" -> {
                    if (published == null) {
                        yield Optional.empty();
                    }
                    Map<String, com.fasterxml.jackson.databind.JsonNode> aspects =
                            new java.util.LinkedHashMap<>(PlannedRecipes.aspects(recipe, null));
                    aspects.put("visibility", json.createObjectNode().put("stage", "everyone"));
                    yield Optional.of(new CatalogueChange(published, recipe.address().toString(), aspects,
                            "Published from " + workshop + ": governor proposal " + proposalId + " (rule " + rule.id()
                                    + "), approved.",
                            "shadow", "put " + recipe.address() + " into use for everyone, in " + published + ": callers"
                                    + " asking for " + recipe.address().name() + "@" + recipe.address().version()
                                    .orElseThrow().part(0) + ".* get it instead of " + serving.address()));
                }
                default -> Optional.empty();
            };
        }
    }

    /** Keeps a record of every approval in {@code log} (spec: the record of decisions). Returns this. */
    public RuleGovernor recording(DecisionLog log) {
        this.decisions = log;
        return this;
    }

    @Override
    public synchronized ApproveResult approve(String proposalId, String by, Duration timeout) {
        Proposal p = pending.get(proposalId);
        ApproveResult result = approveNow(proposalId, timeout);
        if (decisions != null && p != null && !(result instanceof Rejected)) {
            decisions.record(Decision.approved(clock.instant(), by, p, result));
        }
        return result;
    }

    @Override
    public synchronized ApproveResult approveWholeMove(String proposalId, String by, Duration timeout) {
        if (decisions == null) {
            return new Rejected("this governor keeps no record of decisions, so it can't be given a whole move");
        }
        Proposal p = pending.get(proposalId);
        if (p != null && p.wholeMove() == null) {
            return new Rejected(proposalId + " isn't the start of a longer move. Approve it on its own.");
        }
        if (approved().isPresent()) {
            return new Rejected("a whole move is approved already. Take that back first (./demo take-back).");
        }
        String needs = needed.get(proposalId);
        ApproveResult result = approveNow(proposalId, timeout);
        if (result instanceof Applied a) {
            RoutingView.Role taking = canary(a.proposal().toRoles(), a.proposal().capability()).orElseThrow();
            decisions.inAdvance(clock).give(TAKE_OVER, taking.parsedAddress(), by, null, needs, a.proposal().wholeMove());
            decisions.record(Decision.step(clock.instant(), by, a.proposal(), a.generation()));
        }
        return result;
    }

    @Override
    public synchronized CarriedOn carryOn(Duration timeout) {
        Optional<InAdvance.Given> approved = approved();
        if (approved.isEmpty()) {
            return new NothingApproved();
        }
        InAdvance.Given given = approved.get();
        InventorySnapshot snapshot;
        switch (inventory.observe(timeout)) {
            case Inventory.Unavailable u -> {
                return new StillWaiting(List.of("inventory unavailable: " + u.reason()));
            }
            case Inventory.Observed o -> snapshot = o.snapshot();
        }
        List<RoutingView.Role> current = roles(snapshot);
        Optional<RoutingView.Role> taking = taking(current, given);
        Decision last = decisions.lastStep().orElse(null);
        if (last == null || last.generation() != snapshot.generation() || !Tables.render(current).equals(last.table())
                || taking.isEmpty()) {
            return end(given, "Where calls go was changed in some other way, so this is no longer the move that was"
                    + " approved.");
        }
        RuleTable table;
        Catalogue cat;
        try {
            table = rules.get();
            cat = catalogue.get().catalogue();
        } catch (Exception e) {
            return new StillWaiting(List.of(e.getMessage()));
        }
        if (!needs(table, taking.get()).equals(given.needs())) {
            return end(given, "The rules it was approved under have changed.");
        }
        if (withdrawn(cat, taking.get().capability(), given.subject())) {
            return end(given, given.subject() + " has been withdrawn from the catalogue.");
        }
        // Whatever the rules say about it: one answer that differs is enough.
        State state = new State(taking.get().capability(), current, cat, snapshot, null);
        if (snapshot.evidence().comparisons().stream().anyMatch(c -> c.mismatches() > 0)) {
            return end(given, "The versions disagree: " + String.join("; ", state.mismatchDetails()) + ".");
        }
        return switch (propose(timeout)) {
            case Proposed p when p.proposal().capability().equals(taking.get().capability())
                    && table.takingOver(p.proposal().rule()) -> step(given, p.proposal(), timeout);
            case Proposed p -> new StillWaiting(List.of("something else is proposed first: " + p.proposal().id()));
            case Holding h -> end(given, h.why() + " " + String.join("; ", h.details()));
            case Waiting w -> new StillWaiting(w.reasons());
            case NoChange n -> new StillWaiting(List.of(n.reason()));
            case Unavailable u -> new StillWaiting(List.of(u.reason()));
        };
    }

    private CarriedOn step(InAdvance.Given given, Proposal p, Duration timeout) {
        return switch (approveNow(p.id(), timeout)) {
            case Applied a -> {
                decisions.record(Decision.step(clock.instant(), given.by(), p, a.generation()));
                boolean finished = taking(p.toRoles(), given).isEmpty();
                if (finished) {
                    end(given, given.subject() + " answers everyone, so the move is finished.");
                }
                yield new Moved(a.generation(), p, finished);
            }
            case Rejected r -> new StillWaiting(List.of(r.reason()));
            case NeedsRebuild r -> new StillWaiting(List.of(r.how()));
            case Changed c -> throw new IllegalStateException("a step of a move changes where calls go, not a catalogue");
        };
    }

    @Override
    public synchronized CarriedOn takeBack(String by, Duration timeout) {
        Optional<InAdvance.Given> approved = approved();
        if (approved.isEmpty()) {
            return new NothingApproved();
        }
        String why = "Taken back, so each step is asked for again.";
        decisions.inAdvance(clock).takeBack(TAKE_OVER, approved.get().subject(), by, why);
        return new Ended(why);
    }

    /** The whole move that is approved now, if one is. There is never more than one. */
    private Optional<InAdvance.Given> approved() {
        return decisions == null ? Optional.empty() : decisions.inAdvance(clock).held().stream()
                .filter(g -> g.kind().equals(TAKE_OVER)).findFirst();
    }

    private Ended end(InAdvance.Given given, String why) {
        decisions.inAdvance(clock).takeBack(TAKE_OVER, given.subject(), Approvals.GOVERNOR, why);
        return new Ended(why);
    }

    /** What an approval of a whole move rests on: where the version runs, and the rules. */
    private static String needs(RuleTable rules, RoutingView.Role taking) {
        return taking.capability() + " " + ("local".equals(taking.bindingType()) ? "inside the app" : "at " + taking.url())
                + "; " + rules.rulesForTakingOver();
    }

    /** The version of {@code capability} that answers some of the customers, if there is one. */
    private static Optional<RoutingView.Role> canary(List<RoutingView.Role> roles, String capability) {
        return roles.stream().filter(r -> r.role().equals("canary") && r.capability().equals(capability)).findFirst();
    }

    /** Where the version whose move was approved answers some of the customers, if it does. */
    private static Optional<RoutingView.Role> taking(List<RoutingView.Role> roles, InAdvance.Given given) {
        return roles.stream().filter(r -> r.role().equals("canary") && r.parsedAddress().equals(given.subject())).findFirst();
    }

    /** Whether a version may not be used any more: withdrawn, or not in the catalogue at all. */
    private static boolean withdrawn(Catalogue cat, String capability, Address version) {
        return cat.find(capability, version).map(Catalogue.Version::isWithdrawn).orElse(true);
    }

    /** What is left of the move that {@code rule} starts, in words, or null if that is its last step or it starts none. */
    private static String wholeMove(RuleTable table, RuleTable.Rule rule, Catalogue cat,
            String capability, List<RoutingView.Role> next) {
        List<Integer> shares = table.sharesFrom(rule);
        if (shares.size() < 2) {
            return null;
        }
        RoutingView.Role taking = canary(next, capability).orElseThrow();
        if (withdrawn(cat, capability, taking.parsedAddress())) {
            return null;
        }
        return "Let " + taking.address() + ("local".equals(taking.bindingType()) ? " inside the app" : " as a service")
                + " answer " + shares.getFirst() + "% of calls, then " + String.join(", then ", shares.stream().skip(1)
                        .map(s -> s == 100 ? "every call" : s + "%").toList()) + ". Each step needs its own evidence first, and one answer that differs ends the approval.";
    }

    private ApproveResult approveNow(String proposalId, Duration timeout) {
        Proposal p = pending.get(proposalId);
        if (p == null) {
            return new Rejected("no pending proposal '" + proposalId + "'. Ask for a new one (./demo propose).");
        }
        InventorySnapshot snapshot;
        switch (inventory.observe(timeout)) {
            case Inventory.Unavailable u -> {
                return new Rejected("cannot check the live table: " + u.reason());
            }
            case Inventory.Observed o -> snapshot = o.snapshot();
        }
        if (snapshot.generation() != p.basedOnGeneration()) {
            pending.remove(proposalId);
            return new Rejected("the address table has changed since this proposal was made (it was number " + p.basedOnGeneration()
                    + ", and is now number " + snapshot.generation() + "). Ask for a new one.");
        }
        if (p.change() != null) {
            return approveChange(p, snapshot);
        }
        try {
            Tables.guardHumanOnly(roles(snapshot), p.toRoles());
        } catch (IllegalStateException e) {
            return new Rejected(e.getMessage());
        }
        if (p.needsRebuild()) {
            return new NeedsRebuild(p, "This runs " + p.capability() + " inside the app, and the running app wasn't built "
                    + "with it. Rebuild and restart the app with it inside, then apply this table (./demo approve does both).");
        }
        return switch (sink.apply(p.toTable(), "governor proposal " + p.id() + " (rule " + p.rule() + ")")) {
            case TableSink.Accepted a -> {
                pending.remove(proposalId);
                yield new Applied(a.generation(), p);
            }
            case TableSink.Refused r -> new Rejected("the app refused the table: " + r.reason());
        };
    }

    /** Appends an approved catalogue change, if what it changes is still as it was when proposed. */
    private ApproveResult approveChange(Proposal p, InventorySnapshot snapshot) {
        CatalogueChange c = p.change();
        if (catalogueSink == null) {
            return new Rejected("this governor can't write to a catalogue");
        }
        CatalogueView view;
        try {
            view = catalogue.get();
        } catch (Exception e) {
            return new Rejected("cannot read the catalogue to check the proposal still holds: " + e.getMessage());
        }
        if (DEPRECATED.equals(c.from())) {
            if (notNeeded(view.catalogue(), p.capability(), snapshot).filter(s -> s.address().toString().equals(c.entry())).isEmpty()) {
                pending.remove(p.id());
                return new Rejected("something has changed, and " + c.entry() + " may be needed again, or is withdrawn already."
                        + " Ask for a new proposal.");
            }
            return append(p);
        }
        Optional<Recipe> now = view.catalogue().outcomes().stream()
                .filter(r -> r.address().toString().equals(c.entry())).findFirst();
        if (now.isEmpty() || !view.from().containsKey(c.entry())) {
            pending.remove(p.id());
            return new Rejected(c.entry() + " is no longer a recipe in the workshop (published already?). Ask for a"
                    + " new proposal.");
        }
        String stage = (now.get().visibility() == null ? Visibility.Stage.EVERYONE : now.get().visibility().stage())
                .name().toLowerCase(java.util.Locale.ROOT);
        if (!stage.equals(c.from())) {
            pending.remove(p.id());
            return new Rejected(c.entry() + " is at stage " + stage + " now, not " + c.from()
                    + " as when proposed. Ask for a new proposal.");
        }
        return append(p);
    }

    private ApproveResult append(Proposal p) {
        CatalogueChange c = p.change();
        return switch (catalogueSink.append(c.catalogue(), c.entry(), c.aspects(), c.note())) {
            case CatalogueSink.Accepted a -> {
                pending.remove(p.id());
                yield new Changed(c.catalogue(), a.changeNumber(), p);
            }
            case CatalogueSink.Refused r -> new Rejected(c.catalogue() + " refused the change: " + r.reason());
        };
    }

    @Override
    public Optional<Proposal> proposal(String proposalId) {
        return Optional.ofNullable(pending.get(proposalId));
    }

    private static List<RoutingView.Role> roles(InventorySnapshot s) {
        return s.placements().stream()
                .map(p -> new RoutingView.Role(p.capability(), p.role(), p.address(), p.bindingType(), p.url(),
                        p.weight()))
                .toList();
    }

    /** The situation of one capability, and the moves the rules can make from it. */
    private static final class State {
        final String capability;
        final List<RoutingView.Role> all;
        final Catalogue cat;
        final InventorySnapshot snapshot;
        final EvidenceView evidence;
        final RoutingView.Role serving;
        final RoutingView.Role shadow;
        final RoutingView.Role canary;
        /** What a person asked for from this capability, or null. {@code wanted} is its address. */
        final Decision asked;
        final Address wanted;

        State(String capability, List<RoutingView.Role> all, Catalogue cat, InventorySnapshot snapshot, Decision asked) {
            this.capability = capability;
            this.all = all;
            // A version built for a deprecated specification may have been shown to meet the one to use instead.
            this.cat = cat.knowing(snapshot.met());
            this.snapshot = snapshot;
            this.asked = asked;
            this.wanted = asked == null ? null : Address.parse(asked.wanted());
            this.evidence = snapshot.evidence();
            this.serving = find("serve");
            this.shadow = find("shadow");
            this.canary = find("canary");
        }

        RoutingView.Role find(String role) {
            return all.stream().filter(r -> r.capability().equals(capability) && r.role().equals(role)).findFirst()
                    .orElse(null);
        }

        boolean alone() {
            return serving != null && shadow == null && canary == null;
        }

        boolean remote(RoutingView.Role r) {
            return r != null && "remote".equals(r.bindingType());
        }

        boolean local(RoutingView.Role r) {
            return r != null && "local".equals(r.bindingType());
        }

        boolean sameVersion(RoutingView.Role r) {
            return r.parsedAddress().equals(serving.parsedAddress());
        }

        boolean asAsked(Address version) {
            return wanted == null || version.within(wanted);
        }

        /** Whether only one of this and the serving version is what was asked for, so that which is newer doesn't matter. */
        boolean askedApart(RoutingView.Role r) {
            return asAsked(r.parsedAddress()) != asAsked(serving.parsedAddress());
        }

        /** Whether this is to take over from the serving version: it is what was asked for, or else it is newer. */
        boolean comingIn(RoutingView.Role r) {
            return askedApart(r) ? asAsked(r.parsedAddress()) : version(r).isNewerThan(servingMeets());
        }

        /** Whether the serving version has taken over from this one. */
        boolean goingOut(RoutingView.Role r) {
            return askedApart(r) ? !asAsked(r.parsedAddress()) : version(serving).isNewerThan(version(r));
        }

        /** The newest version of the specification that the serving version is known to meet, or was built for. */
        Version servingMeets() {
            return snapshot.met().getOrDefault(serving.parsedAddress(), Set.of()).stream()
                    .map(a -> a.version().orElseThrow()).filter(v -> v.part(0) == version(serving).part(0))
                    .filter(v -> v.isNewerThan(version(serving))).max(Version::compareTo).orElse(version(serving));
        }

        /** What was asked for, while anything that answers or is compared isn't that yet; else null. */
        String inAnswerTo() {
            return asked == null || all.stream().filter(r -> r.capability().equals(capability))
                    .allMatch(r -> asAsked(r.parsedAddress())) ? null
                    : "\"" + asked.why() + "\"" + (asked.by() == null ? "" : " (" + asked.by() + ")");
        }

        /** The version that is on its way to answering everyone, or null: also one that comes in to the app, as the same version. */
        RoutingView.Role coming() {
            return canary != null ? canary : shadow != null && (comingIn(shadow) || remote(serving) && local(shadow)
                    && sameVersion(shadow)) ? shadow : null;
        }

        /** The newest specification that the version on its way in could meet: not deprecated, and with test cases. */
        Optional<Catalogue.Spec> newestSpec() {
            RoutingView.Role coming = coming();
            return coming == null ? Optional.empty() : cat.capabilities().get(capability).specs().stream()
                    .filter(s -> s.cases() != null && s.deprecated() == null && !s.isWithdrawn())
                    .filter(s -> s.address().version().orElseThrow().part(0) == version(coming).part(0))
                    .max(java.util.Comparator.comparing(s -> s.address().version().orElseThrow()));
        }

        /** How the version on its way in did on the newest specification's test cases: one result for each instance. */
        List<InventorySnapshot.Shown> onNewest() {
            return newestSpec().map(spec -> snapshot.shown().stream().filter(s -> s.version().equals(coming().address())
                    && s.spec().equals(spec.address().toString())).toList()).orElse(List.of());
        }

        boolean meetsNewest() {
            return newestSpec().map(spec -> snapshot.met().getOrDefault(coming().parsedAddress(), Set.of())
                    .contains(spec.address())).orElse(true);
        }

        /** Whether that is only because it hasn't answered them all yet. */
        boolean newestNotShownYet() {
            return !meetsNewest() && onNewest().stream().allMatch(InventorySnapshot.Shown::meets);
        }

        List<String> missesNewest() {
            String spec = newestSpec().orElseThrow().address().toString();
            return newestNotShownYet() ? List.of(coming().address() + " hasn't been sent the test cases of " + spec + " yet")
                    : onNewest().stream().filter(s -> !s.meets()).map(s -> coming().address() + " got " + s.wrong().size()
                            + " of the " + s.sent() + " test cases of " + spec + " wrong: " + String.join(", ", s.wrong())).toList();
        }

        /**
         * What is wrong with the version that is on its way to answering everyone, if what it was built for is deprecated
         * and it hasn't been shown to meet a specification that isn't.
         * One that serves already carries on, and so does an older one that is only there to compare with.
         */
        List<String> deprecatedComingIn() {
            RoutingView.Role coming = coming();
            return coming == null ? List.of() : cat.find(capability, coming.parsedAddress())
                    .flatMap(Catalogue.Version::deprecation).map(d -> List.of(coming.address() + " " + d)).orElse(List.of());
        }

        /**
         * The version to bring in, if there is one: the newest that is as asked for, isn't withdrawn, deprecated or planned,
         * and can run as a service. Where it may run is the governor's own condition. It has to be better than the serving
         * version: as asked for where that isn't, or newer than all that the serving version meets.
         */
        Optional<Catalogue.Version> toBringIn() {
            if (serving == null) {
                return Optional.empty();
            }
            Address c = serving.parsedAddress();
            Address any = (wanted == null ? Address.of(c.kind(), c.name()) : wanted).at("*");
            return cat.resolve(any, v -> v.allows("remote") && v.deprecated() == null).chosen()
                    .filter(v -> !asAsked(c) || v.address().version().orElseThrow().isNewerThan(servingMeets()));
        }

        static Version version(RoutingView.Role r) {
            return r.parsedAddress().version().orElseThrow(
                    () -> new IllegalStateException(r.address() + " (" + r.role() + ") names no version"));
        }

        boolean matches(RuleTable.Rule rule) {
            return switch (rule.when()) {
                case "shadow-withdrawn" -> shadow != null
                        && cat.find(capability, shadow.parsedAddress()).map(Catalogue.Version::isWithdrawn).orElse(false);
                case "coming-in-misses-newest" -> !meetsNewest();
                case "coming-in-deprecated" -> !deprecatedComingIn().isEmpty();
                case "mismatch" -> evidence.comparisons().stream().anyMatch(c -> c.mismatches() > 0);
                case "serving-alone-newer" -> alone() && remote(serving)
                        && toBringIn().isPresent();
                case "shadow-newer" -> shadow != null && comingIn(shadow);
                case "canary-below" -> canary != null && canary.weight() != null && canary.weight() < rule.weight();
                case "canary-at-least" -> canary != null && canary.weight() != null && canary.weight() >= rule.weight();
                case "shadow-older" -> shadow != null && goingOut(shadow);
                case "serving-alone-remote" -> alone() && remote(serving)
                        && toBringIn().isEmpty()
                        && cat.find(capability, serving.parsedAddress()).map(v -> v.allows("local")).orElse(false);
                // The same version, in-process beside the service: the module coming into the app.
                case "in-process-shadow" -> shadow != null && remote(serving) && local(shadow) && sameVersion(shadow);
                case "service-shadow" -> shadow != null && local(serving) && remote(shadow) && sameVersion(shadow);
                default -> false;
            };
        }

        Optional<String> gateShortfall(RuleTable.Rule rule) {
            if (rule.gate() == null) {
                return Optional.empty();
            }
            if (evidence.comparisons().isEmpty()) {
                return Optional.of(rule.gate() + " answers in a row have to match before the next move, and nothing"
                        + " has been compared yet (rule " + rule.id() + ")");
            }
            long worst = evidence.comparisons().stream().mapToLong(EvidenceView.Comparison::consecutiveMatches).min()
                    .orElse(0);
            if (worst < rule.gate()) {
                return Optional.of(rule.gate() + " answers in a row have to match before the next move. So far " + worst
                        + " have (rule " + rule.id() + ")");
            }
            return Optional.empty();
        }

        String gateText(RuleTable.Rule rule) {
            if (rule.gate() == null) {
                return null;
            }
            long worst = evidence.comparisons().stream().mapToLong(EvidenceView.Comparison::consecutiveMatches).min()
                    .orElse(0);
            String cases = RuleTable.TAKING_OVER.contains(rule.propose()) ? onNewest().stream().findFirst()
                    .map(s -> "right on " + s.sent() + " of " + s.sent() + " test cases of " + s.spec() + "; ").orElse("") : "";
            return cases + worst + " answers in a row matched, and none differed (" + rule.gate() + " are needed), comparing "
                    + String.join("; ", evidence.comparisons().stream().map(EvidenceView.Comparison::describe).toList());
        }

        /**
         * Each comparison that has mismatched, naming the instances compared and the topology it was last seen on,
         * then each outcome whose shadow result differed, with the two results, then each departure from a plan.
         */
        List<String> mismatchDetails() {
            List<String> details = new ArrayList<>();
            evidence.comparisons().stream().filter(c -> c.mismatches() > 0)
                    .map(c -> c.describe() + ": " + c.mismatches() + " of " + c.total() + " answers differed"
                            + (c.topology() == null ? "" : ", last seen on " + c.topology()))
                    .forEach(details::add);
            evidence.outcomes().stream().filter(o -> o.mismatches() > 0)
                    .map(o -> o.describe() + ": the shadow's result differed in " + o.mismatches() + " of "
                            + o.total() + describe(o.lastMismatch()))
                    .forEach(details::add);
            evidence.departures().stream().map(EvidenceView.Departure::describe).forEach(details::add);
            return details;
        }

        /**
         * The requests they differed on that no test case asks: somebody has to say which answer is right, and then each can
         * become one. Only where there are test cases.
         */
        List<String> notCovered() {
            Optional<Catalogue.Spec> spec = newestSpec();
            if (spec.isEmpty()) {
                return List.of();
            }
            Set<com.fasterxml.jackson.databind.JsonNode> asked = new java.util.HashSet<>();
            spec.get().cases().path("cases").forEach(c -> asked.add(c.path("ask")));
            List<String> out = new ArrayList<>();
            evidence.comparisons().forEach(c -> c.differed().stream().filter(d -> !asked.contains(d.input())).forEach(d ->
                    out.add("no test case of " + spec.get().address() + " asks for " + d.asked() + ": " + c.served()
                            + " says " + d.served() + ", and " + c.shadow() + " says " + d.shadow())));
            return out;
        }

        private static String describe(EvidenceView.OutcomeMismatch m) {
            if (m == null) {
                return "";
            }
            String shadow = m.shadowError() != null ? "the shadow failed: " + m.shadowError() : "the shadow gave " + m.shadow();
            return "; the last time, " + m.served() + " was served and " + shadow
                    + (m.topology() == null ? "" : ", on " + m.topology());
        }

        Optional<List<RoutingView.Role>> apply(RuleTable.Rule rule) {
            List<RoutingView.Role> next = new ArrayList<>();
            switch (rule.propose()) {
                case "shadow-newest" -> {
                    Optional<Catalogue.Version> n = toBringIn();
                    // At one of its instances: the first that answers now, or else the first there is.
                    Optional<String> url = n.flatMap(v -> snapshot.addresses(v).stream().findFirst());
                    if (url.isEmpty()) {
                        return Optional.empty();
                    }
                    next.add(serving);
                    next.add(role("shadow", n.get().address().toString(), "remote", url.get(), null));
                }
                case "canary" -> {
                    RoutingView.Role c = canary != null ? canary : shadow;
                    next.add(serving);
                    next.add(role("canary", c.address(), c.bindingType(), c.url(), rule.weight()));
                }
                case "promote" -> {
                    next.add(role("serve", canary.address(), canary.bindingType(), canary.url(), null));
                    next.add(role("shadow", serving.address(), serving.bindingType(), serving.url(), null));
                }
                case "drop-shadow" -> next.add(serving);
                case "shadow-in-process" -> {
                    next.add(serving);
                    next.add(role("shadow", serving.address(), "local", null, null));
                }
                default -> {
                    return Optional.empty();
                }
            }
            return Optional.of(inPlace(next));
        }

        /** Puts this capability's new roles where its old ones were, so other entries keep their place. */
        List<RoutingView.Role> inPlace(List<RoutingView.Role> mine) {
            List<RoutingView.Role> out = new ArrayList<>();
            boolean placed = false;
            for (RoutingView.Role r : all) {
                if (!r.capability().equals(capability)) {
                    out.add(r);
                } else if (!placed) {
                    out.addAll(mine);
                    placed = true;
                }
            }
            return out;
        }

        RoutingView.Role role(String role, String address, String type, String url, Integer weight) {
            return new RoutingView.Role(capability, role, address, type, url, weight);
        }

        String describe() {
            StringBuilder sb = new StringBuilder(serving.address()).append(" answers everyone, ")
                    .append(local(serving) ? "inside the app" : "as a service");
            if (shadow != null) sb.append(", compared with ").append(shadow.address());
            if (canary != null) sb.append(" but the ").append(canary.weight()).append("% given to ").append(canary.address());
            if (alone() && "local".equals(serving.bindingType())) sb.append(", so it has nowhere further to go");
            return sb.toString();
        }
    }
}
