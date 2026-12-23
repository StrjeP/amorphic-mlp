package dev.amorphic.demo.compose;

import dev.amorphic.access.Handler;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Router;
import dev.amorphic.envelope.InstanceRef;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * The capabilities that run inside the app: positions and sum always, and batch-convert once pricing-calc-core is
 * inside too. Each is a part of the app's own instance
 * (spec 01: the host's identity plus the part's name), reached by a local binding, so there is no service, stage
 * file or handshake for them.
 */
public final class LocalCapabilities {

    public static final Address POSITIONS = Address.parse("pkg:amorphic/positions@1.0?lang=java");
    public static final Address SUM = Address.parse("pkg:amorphic/sum@1.0?lang=java");
    /** Converts a list of amounts in one call; runs only once pricing-calc-core is inside the app. */
    public static final Address BATCH_CONVERT = Address.parse("pkg:amorphic/batch-convert@1.0?lang=java");

    private record Local(Address address, Router.Leg leg) {}

    private final List<Local> locals;

    public LocalCapabilities(Instance self, Path accounts) {
        this(self, accounts, Optional.empty());
    }

    /** @param batchConvert the batch-convert handler, when the module is inside the app (else it isn't offered) */
    public LocalCapabilities(Instance self, Path accounts, Optional<Handler> batchConvert) {
        List<Local> l = new java.util.ArrayList<>(List.of(local(self, POSITIONS, new PositionsHandler(accounts)),
                local(self, SUM, new SumHandler())));
        batchConvert.ifPresent(h -> l.add(local(self, BATCH_CONVERT, h)));
        this.locals = List.copyOf(l);
    }

    /** The addresses running here. */
    public List<Address> running() {
        return locals.stream().map(Local::address).toList();
    }

    private static Local local(Instance self, Address address, Handler handler) {
        InstanceRef part = InstanceRef.of(Instance.part(self, Instance.partName(address), address));
        return new Local(address, new Router.Leg("serve", address, "local", null, part, false,
                new LocalBinding(handler)));
    }

    /** The route for a step one of these serves, or empty. */
    public Optional<Router.Route> route(Recipe.Step step) {
        return locals.stream().filter(l -> step.capability().matches(l.address())).findFirst()
                .map(l -> Router.Route.of(l.leg()));
    }
}
