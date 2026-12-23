package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.access.Handler;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.composer.CompositionException;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Router;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.envelope.Quality;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Steps that run in the app, each under its own address, and the composer's router to them. */
abstract class Parts implements Router {

    static final String KIND = "capacity";

    /** A step's work: reads the request, fills the reply, and adds what it measured. */
    interface Work {
        void run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts);
    }

    private final Map<Address, Router.Leg> legs = new LinkedHashMap<>();

    static String text(JsonNode request, String field) {
        String v = request.path(field).asText("");
        if (v.isBlank()) {
            throw new IllegalArgumentException("the request has no '" + field + "'");
        }
        return v;
    }

    void add(Instance self, String name, Address replies, Work work) {
        add(self, name, "1.0?lang=java", replies, work);
    }

    /** As above, for a later version or another form of one, such as {@code 1.1?lang=java}. */
    void add(Instance self, String name, String version, Address replies, Work work) {
        Address address = Address.parse("pkg:" + KIND + "/" + name + "@" + version);
        Handler handler = request -> {
            ObjectNode reply = Envelope.body();
            List<Quality.Fact> facts = new ArrayList<>();
            try {
                work.run(request.primary().body(), reply, facts);
                return new Quality(facts).on(Envelope.reply(request, new Aspect(replies, reply)));
            } catch (RuntimeException e) {
                return Envelope.error(request, e.getMessage() == null ? e.toString() : e.getMessage());
            }
        };
        legs.put(address, new Router.Leg("serve", address, "local", null,
                InstanceRef.of(Instance.part(self, name, address)), false, new LocalBinding(handler)));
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
                return legs.entrySet().stream().filter(l -> step.capability().matches(l.getKey())).findFirst()
                        .map(l -> Route.of(l.getValue()))
                        .orElseThrow(() -> new CompositionException("nothing in the app serves " + step.capability()));
            }
        };
    }
}
