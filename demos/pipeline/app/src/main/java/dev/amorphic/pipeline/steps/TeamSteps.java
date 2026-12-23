package dev.amorphic.pipeline.steps;

import dev.amorphic.access.Handler;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.composer.CompositionException;
import dev.amorphic.composer.Fusible;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Router;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.pipeline.data.DatasetStore;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Every team's step, each a part of the app's own instance (spec 01: the host's identity plus the part's name),
 * reached by a local binding. The teams' code runs in one app (decision 12): a real estate would start with each
 * team's step as its own service and fold them in first, as the pricing tour's act 2 does; the demo starts after.
 *
 * <p>Also the composer's router: every step is served by the first local capability its address matches (where two
 * majors of a name run, the higher is listed first, so a step that names no version gets it; a fix is listed after
 * the version it fixes, so only a recipe asking for it exactly gets it). There is one routing generation, since
 * nothing moves yet.
 */
public final class TeamSteps implements Router {

    public static final String KIND = "pipeline";

    private record Local(Address address, Router.Leg leg, Handler handler) {}

    private final List<Local> locals;

    private final java.util.concurrent.atomic.AtomicBoolean faultInPass = new java.util.concurrent.atomic.AtomicBoolean();

    /**
     * Forces a fault for the demo (slice 7): while set, the sum, ending a pass, loses the pass's last order, as an
     * off-by-one in the pass would. Only a fused pass is affected; the teams' recipe runs each step whole.
     */
    public void faultInPass(boolean on) {
        faultInPass.set(on);
    }

    /** Whether every shop that owes a file for the night has sent one: a condition Intake finds, once they owe any. */
    public static final String EVERY_SHOP = LandOrders.EVERY_SHOP;

    private volatile java.util.function.Function<String, Integer> owed = night -> 0;
    private volatile java.util.function.Function<String, List<String>> missing = night -> List.of();

    /**
     * Has Intake hold a night until every shop's file is in (act 3): {@code owed} is how many owe one for a night, and
     * {@code missing} which of them haven't sent it.
     */
    public void expecting(java.util.function.Function<String, Integer> owed,
            java.util.function.Function<String, List<String>> missing) {
        this.owed = owed;
        this.missing = missing;
    }

    /** What is wrong with a shop's file, by the check Intake makes of each, or null. */
    public static String problem(dev.amorphic.pipeline.data.Table file, String name) {
        return OrderChecks.fields(file, name).problem();
    }

    public TeamSteps(Instance self, DatasetStore store) {
        Map<String, Handler> handlers = new LinkedHashMap<>();
        handlers.put("intake-land-orders@1.0", new LandOrders(store, night -> owed.apply(night), night -> missing.apply(night)));
        handlers.put("cleaning-check-fields@1.0", new CheckFields(store));
        handlers.put("cleaning-dedupe@1.0", new Dedupe(store));
        handlers.put("enrichment-check-duplicates@1.0", new CheckDuplicates(store));
        handlers.put("enrichment-pick-customers@1.0", new PickCustomers(store));
        handlers.put("enrichment-join-customers@2.0", new JoinCustomers(store));
        handlers.put("enrichment-join-customers@1.0", new JoinCustomers(store));
        handlers.put("reporting-check-fields@1.0", new CheckFields(store));
        handlers.put("reporting-check-duplicates@1.0", new CheckDuplicates(store));
        handlers.put("reporting-sum-by-region@1.0", new SumByRegion(store, faultInPass, false));
        // The refund fix (slice 9) is listed after the version it fixes: only a recipe that asks for it exactly gets it.
        handlers.put("reporting-sum-by-region@1.1", new SumByRegion(store, faultInPass, true));
        // The simple pipeline's sum: only its own catalogue (run/simple/) names it.
        handlers.put("reporting-sum-by-shop@1.0", new SumByShop(store));
        // Act 2: the Stock team's steps. Nothing asks for them until the books are started.
        handlers.put("stock-sum-by-book@1.0", new SumByBook(store));
        handlers.put("stock-popular-titles@1.0", new PopularTitles(store));
        this.locals = handlers.entrySet().stream().map(e -> local(self, e.getKey(), e.getValue())).toList();
    }

    /** {@code nameAndVersion} is {@code <name>@<version>}; where two versions of a name run, the higher is listed first. */
    private static Local local(Instance self, String nameAndVersion, Handler handler) {
        Address address = Address.parse("pkg:" + KIND + "/" + nameAndVersion + "?lang=java");
        // Each part has an identity of its own: a second major of a name is a part of its own.
        String major = address.version().orElseThrow().toString().split("\\.")[0];
        String name = major.equals("1") ? address.name() : address.name() + "-" + major;
        InstanceRef part = InstanceRef.of(Instance.part(self, name, address));
        return new Local(address, new Router.Leg("serve", address, "local", null, part, false,
                new LocalBinding(handler)), handler);
    }

    /** The addresses running here. */
    public List<Address> running() {
        return locals.stream().map(Local::address).toList();
    }

    @Override
    public Routing begin() {
        return new Routing() {
            @Override
            public long generation() {
                return 1;
            }

            @Override
            public Route route(Recipe.Step step) {
                return locals.stream().filter(l -> step.capability().matches(l.address())).findFirst()
                        .map(l -> Route.of(l.leg()))
                        .orElseThrow(() -> new CompositionException("nothing in the app serves " + step.capability()));
            }

            // Every step runs in the app, so any that works row by row can share a pass (decision 11).
            @Override
            public Optional<Fusible> fusible(Router.Leg served) {
                return locals.stream().filter(l -> l.address().equals(served.resolved())).findFirst()
                        .map(Local::handler).filter(Fusible.class::isInstance).map(Fusible.class::cast);
            }
        };
    }
}
