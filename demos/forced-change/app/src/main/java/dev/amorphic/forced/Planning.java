package dev.amorphic.forced;

import dev.amorphic.addressing.Address;
import dev.amorphic.builds.Rewrites;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.Contract;
import dev.amorphic.planner.Cost;
import dev.amorphic.planner.Plan;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import dev.amorphic.planner.Problem;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The goal, "nothing running contains the old library", and a plan for it (slice 5, panel 2).
 *
 * <p>The goal is put to the planner as facts about the system: each affected build is <em>affected</em>, and each is
 * wanted <em>patched</em>. Every way of patching a service is an action with a contract and a cost in tokens: have
 * the AI write a rewrite from the release notes (the recorded cost), prove it, have a person approve it, apply it to a service (nothing), or
 * have the AI change the service by itself (what that cost where it was recorded, and the average of those where it
 * wasn't, said to be an estimate). The planner is given no preference. It weighs tokens, so it reuses the rewrite
 * when that is cheaper, and changes services directly when it isn't.
 *
 * <p>What nothing can do shows as no plan: labels holds the library inside a supplier's, and nothing here changes
 * that. The rest is planned without it. The order shown is the planner's, with the services customers can reach first
 * wherever the plan leaves the order open.
 */
final class Planning {

    private static final String TOKENS = "tokens";
    private static final String NAME = "tidy-dates-upgrade";
    private static final Address REQUEST = Address.parse("pkg:schema/step-request@1.0");
    private static final Clause NOTES = Clause.parse("pkg:schema/release-notes@1.0 is published");
    private static final Clause WRITTEN = Clause.parse("pkg:schema/rewrite@1.0 is written");
    private static final Clause PROVED = Clause.parse("pkg:schema/rewrite@1.0 is proved");
    private static final Clause APPROVED = Clause.parse("pkg:schema/rewrite@1.0 is approved");

    /** One step of the plan, in words. */
    record Step(int number, String does, String service, String faces, long tokens, boolean estimated) {
    }

    /** What changing each service directly would cost instead, with no rewrite. */
    record Directly(long tokens, List<String> measured, List<String> estimated) {
    }

    /** A service nothing can patch, and what is missing. */
    record Cannot(String service, String faces, String why) {
    }

    record Planned(String goal, String plan, List<Step> steps, long tokens, Directly directly, List<String> already,
            List<Cannot> cannot, String rewrite, String chose, List<Trials.Tried> faulty) {
    }

    private final Notices notices;
    private final Services services;
    private final Trials trials;
    private final Patching patching;

    Planning(Notices notices, Services services, Trials trials, Patching patching) {
        this.notices = notices;
        this.services = services;
        this.trials = trials;
        this.patching = patching;
    }

    Planned plan(String notice) throws IOException {
        Notices.Found found = notices.find(notice);
        Patching.Recorded recorded = patching.recorded();
        Rewrites.State rewrite = patching.state();
        // A service patched by a version since withdrawn is not done: it is gone back over.
        Set<String> patched = new LinkedHashSet<>();
        Set<String> again = new LinkedHashSet<>();
        for (Trials.Trial trial : trials.all()) {
            (patching.stands(trial.service()) ? patched : again).add(trial.service());
        }

        // Who is affected, which of them our own code could change, and what changing each directly costs.
        List<Notices.Containing> affected = new ArrayList<>(found.contain());
        for (String service : again) {
            if (affected.stream().noneMatch(one -> one.service().equals(service))) {
                affected.add(new Notices.Containing(service, services.service(service).faces(),
                        services.service(service).build().hash().substring(0, 8), List.of()));
            }
        }
        affected.sort(Comparator.comparingInt((Notices.Containing one) -> exposure(one.faces()))
                .thenComparing(Notices.Containing::service));
        Map<String, Boolean> own = new LinkedHashMap<>();
        for (Notices.Containing one : affected) {
            own.put(one.service(), usesItself(one.service()));
        }
        long average = Math.round(recorded.directly().values().stream().mapToInt(Integer::intValue).average().orElse(0));

        List<Notices.Containing> toPlan = affected.stream().filter(one -> !patched.contains(one.service())).toList();
        Map<String, Clause> have = new LinkedHashMap<>();
        have.put("notes", NOTES);
        if (rewrite == Rewrites.State.APPROVED) {
            have.put("rewrite", APPROVED);
        } else if (rewrite == Rewrites.State.PROVED) {
            have.put("rewrite", PROVED);
        } else if (rewrite == Rewrites.State.WRITTEN) {
            have.put("rewrite", WRITTEN);
        }
        List<Action> actions = new ArrayList<>(rewriteActions(recorded));
        Set<Clause> wanted = new LinkedHashSet<>();
        Set<String> cannot = new LinkedHashSet<>();
        List<Action> directActions = new ArrayList<>();
        List<Trials.Tried> faulty = new ArrayList<>();
        for (Notices.Containing one : toPlan) {
            have.put(one.service(), affected(one.service()));
            if (own.get(one.service())) {
                actions.add(apply(one.service()));
                Integer cost = recorded.directly().get(one.service());
                // A way of patching that gets a recorded case wrong is no way of patching, however cheap.
                Trials.Tried tried = patching.directly(one.service());
                if (tried != null && tried.wrong() > 0) {
                    faulty.add(tried);
                } else {
                    Action direct = direct(one.service(), cost == null ? average : cost);
                    actions.add(direct);
                    directActions.add(direct);
                }
                wanted.add(patched(one.service()));
            } else {
                cannot.add(one.service());
            }
        }
        List<Cannot> cannots = cannot.stream().map(service -> new Cannot(service, services.service(service).faces(),
                "its own code doesn't use " + Patching.FROM.replace('@', ' ') + "; the library is inside a supplier's, "
                        + "so no rewrite changes that. A person chooses a way out: ways " + service)).toList();

        String goal = "nothing running contains " + Patching.FROM.replace('@', ' ');
        if (wanted.isEmpty()) {
            return new Planned(goal, null, List.of(), 0, null, List.copyOf(patched), cannots, state(rewrite),
                    "nothing left to plan", faulty);
        }
        Set<Address> available = new LinkedHashSet<>();
        actions.forEach(action -> available.add(action.address()));
        PlanResult result = Planner.plan(new Problem(NAME, have, wanted, actions, available, "demo", List.of(TOKENS)));
        if (!(result instanceof PlanResult.Found made)) {
            throw new IllegalStateException("no plan for " + wanted + ": " + result);
        }
        Plan plan = made.plan();
        List<Step> steps = ordered(plan, toPlan, recorded, again, rewrite);
        long tokens = plan.cost().get(TOKENS);

        // The same goal with no rewrite on offer, for the comparison.
        Set<Address> directOnly = new LinkedHashSet<>();
        directActions.forEach(action -> directOnly.add(action.address()));
        Map<String, Clause> haveDirect = new LinkedHashMap<>(have);
        haveDirect.remove("rewrite");
        PlanResult without = Planner.plan(new Problem(NAME, haveDirect, wanted, directActions, directOnly, "demo",
                List.of(TOKENS)));
        Directly directly = null;
        if (without instanceof PlanResult.Found alternative) {
            List<String> measured = new ArrayList<>();
            List<String> estimated = new ArrayList<>();
            for (Notices.Containing one : toPlan) {
                if (own.get(one.service())) {
                    (recorded.directly().containsKey(one.service()) ? measured : estimated).add(one.service());
                }
            }
            directly = new Directly(alternative.plan().cost().get(TOKENS), measured, estimated);
        }
        boolean reuses = plan.addresses().stream().anyMatch(address -> address.contains("/patch-"));
        String chose = reuses
                ? "reuse: one rewrite, then each service patched with it, because " + (faulty.isEmpty() ? "that costs fewest tokens"
                        : "that is the cheapest way known to give right answers")
                : "change each service directly, because that costs fewest tokens";
        return new Planned(goal, plan.address().toString(), steps, tokens, directly, List.copyOf(patched), cannots,
                state(rewrite), chose, faulty);
    }

    private static String state(Rewrites.State state) {
        return state == null ? "not written" : state.name().toLowerCase();
    }

    /** The planner's steps in words, with the services customers can reach first where the plan leaves it open. */
    private List<Step> ordered(Plan plan, List<Notices.Containing> toPlan, Patching.Recorded recorded, Set<String> again,
            Rewrites.State rewrite) {
        Map<String, Notices.Containing> by = toPlan.stream()
                .collect(Collectors.toMap(Notices.Containing::service, one -> one));
        List<Action> steps = new ArrayList<>(plan.steps());
        // Steps that make the rewrite come first, in the planner's order; the rest depend on it alone, so exposure sets theirs.
        List<Action> before = steps.stream().filter(action -> serviceOf(action).isEmpty()).toList();
        List<Action> rest = steps.stream().filter(action -> serviceOf(action).isPresent())
                .sorted(Comparator.comparingInt((Action action) -> exposure(by.get(serviceOf(action).get()).faces()))
                        .thenComparing(action -> serviceOf(action).get()))
                .toList();
        List<Step> out = new ArrayList<>();
        for (Action action : concat(before, rest)) {
            Optional<String> service = serviceOf(action);
            String name = action.name();
            String faces = service.map(s -> by.get(s).faces()).orElse(null);
            boolean estimated = name.equals("write-rewrite") && recorded.estimated()
                    || service.isPresent() && name.startsWith("change-")
                    && !recorded.directly().containsKey(service.get());
            String does;
            if (name.equals("write-rewrite") && rewrite == Rewrites.State.WITHDRAWN) {
                does = "the AI improves the rewrite: it is sent the last version, its examples and what was caught";
            } else if (name.equals("write-rewrite")) {
                does = "the AI writes a rewrite from " + Patching.FROM.replace('@', ' ') + " to "
                        + Patching.TO.replace('@', ' ') + ", from the release notes";
            } else if (name.equals("prove-rewrite")) {
                does = "prove the rewrite: its examples, what it must leave alone, and a second run that finds nothing";
            } else if (name.equals("approve-rewrite")) {
                does = "a person reads the rewrite and approves it by name, before it is used anywhere";
            } else if (name.startsWith("patch-") && again.contains(service.get())) {
                does = "go back over " + service.get() + ": patch its original code again, and see if its build changes";
            } else if (name.startsWith("patch-")) {
                does = "patch " + service.get() + " with the rewrite, then build it and put it on trial";
            } else {
                does = "the AI changes " + service.get() + " by itself, then build it and put it on trial";
            }
            out.add(new Step(out.size() + 1, does, service.orElse(null), faces, action.cost().get(TOKENS), estimated));
        }
        return out;
    }

    private static List<Action> concat(List<Action> a, List<Action> b) {
        List<Action> out = new ArrayList<>(a);
        out.addAll(b);
        return out;
    }

    /** The service a step is about, from its name: {@code patch-checkout}, {@code change-checkout-directly}. */
    private static Optional<String> serviceOf(Action action) {
        String name = action.name();
        if (name.startsWith("patch-")) {
            return Optional.of(name.substring("patch-".length()));
        }
        if (name.startsWith("change-") && name.endsWith("-directly")) {
            return Optional.of(name.substring("change-".length(), name.length() - "-directly".length()));
        }
        return Optional.empty();
    }

    private boolean usesItself(String service) {
        try {
            return Patching.declared(patching.folder(service)).uses().contains(Patching.FROM);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Customers first, then staff, then the warehouse. */
    static int exposure(String faces) {
        return switch (faces) {
            case "customers" -> 0;
            case "staff" -> 1;
            case "warehouse" -> 2;
            default -> 3;
        };
    }

    private static Clause affected(String service) {
        return Clause.parse("pkg:schema/" + service + "-build@1.0 is affected");
    }

    private static Clause patched(String service) {
        return Clause.parse("pkg:schema/" + service + "-build@1.0 is patched");
    }

    private static List<Action> rewriteActions(Patching.Recorded recorded) {
        Action write = new Action(Address.parse("pkg:amorphic/write-rewrite@1.0"),
                new Contract(REQUEST, Map.of("notes", NOTES), Map.of("rewrite", WRITTEN)), Optional.empty(), false,
                Cost.of(Map.of(TOKENS, (long) recorded.rewrite())));
        Action prove = new Action(Address.parse("pkg:amorphic/prove-rewrite@1.0"),
                new Contract(REQUEST, Map.of("rewrite", WRITTEN), Map.of("rewrite", PROVED),
                        Contract.Kind.UPDATE, Map.of()),
                Optional.empty(), false);
        Action approve = new Action(Address.parse("pkg:amorphic/approve-rewrite@1.0"),
                new Contract(REQUEST, Map.of("rewrite", PROVED), Map.of("rewrite", APPROVED),
                        Contract.Kind.UPDATE, Map.of()),
                Optional.empty(), false);
        return List.of(write, prove, approve);
    }

    private static Action apply(String service) {
        return new Action(Address.parse("pkg:amorphic/patch-" + service + "@1.0"),
                new Contract(REQUEST, Map.of("build", affected(service), "rewrite", APPROVED),
                        Map.of("build", patched(service)), Contract.Kind.UPDATE, Map.of()),
                Optional.empty(), false);
    }

    private static Action direct(String service, long tokens) {
        return new Action(Address.parse("pkg:amorphic/change-" + service + "-directly@1.0"),
                new Contract(REQUEST, Map.of("build", affected(service)), Map.of("build", patched(service)),
                        Contract.Kind.UPDATE, Map.of()),
                Optional.empty(), false, Cost.of(Map.of(TOKENS, tokens)));
    }
}
