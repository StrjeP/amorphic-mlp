package dev.amorphic.envelope;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A message (spec 02): a header, the {@code id} and the {@code purpose}, plus named aspects. Nothing else sits at
 * the top level.
 *
 * <p>The purpose is the address of the envelope's own specification, which says which aspects must be present.
 * There are two in pass 1, {@link #REQUEST} and {@link #REPLY}; both need a {@value #PRIMARY_ASPECT} and a
 * {@value #CAUSATION} aspect. The primary aspect carries what the envelope is for: in a request, what is asked;
 * in a reply, the result or the error. The others say more about it (why it happened, and later who sent it, and so
 * on). Any other aspects are kept and can be ignored.
 */
public record Envelope(String id, Address purpose, Map<String, Aspect> aspects) {

    public static final Address REQUEST = Address.parse("pkg:envelope/request@1.0");
    public static final Address REPLY = Address.parse("pkg:envelope/reply@1.0");
    public static final Address CAUSATION_SCHEMA = Address.parse("pkg:schema/causation@1.0");
    public static final Address ERROR_SCHEMA = Address.parse("pkg:schema/error@1.0");

    public static final String PRIMARY_ASPECT = "primary";
    public static final String CAUSATION = "causation";

    private static final Address ANY_ERROR = Address.of("schema", "error").at("*");

    public Envelope {
        if (id == null || id.isBlank()) {
            throw new EnvelopeException("an envelope needs an id");
        }
        if (purpose == null) {
            throw new EnvelopeException("envelope " + id + " has no purpose");
        }
        aspects = Collections.unmodifiableMap(new LinkedHashMap<>(aspects == null ? Map.of() : aspects));
        if (purpose.equals(REQUEST) || purpose.equals(REPLY)) {
            for (String required : List.of(PRIMARY_ASPECT, CAUSATION)) {
                if (!aspects.containsKey(required)) {
                    throw new EnvelopeException("envelope " + id + " is a " + purpose + ", which needs a '"
                            + required + "' aspect; it has " + (aspects.isEmpty() ? "none" : aspects.keySet()));
                }
            }
        }
    }

    /** A request whose primary aspect is {@code primary}, caused by {@code causedBy} (for example the id of an incoming request). */
    public static Envelope request(Aspect primary, String... causedBy) {
        return new Envelope(newId(), REQUEST, standard(primary, List.of(causedBy)));
    }

    /** The reply to {@code request}: its causation names the request. */
    public static Envelope reply(Envelope request, Aspect primary) {
        return new Envelope(newId(), REPLY, standard(primary, List.of(request.id())));
    }

    /** A reply saying the request could not be done, and why. */
    public static Envelope error(Envelope request, String reason) {
        return reply(request, errorAspect(reason));
    }

    /** A primary aspect saying something failed, under the framework's own error schema. */
    public static Aspect errorAspect(String reason) {
        ObjectNode body = JsonNodeFactory.instance.objectNode().put("error", reason == null ? "unknown error" : reason);
        return new Aspect(ERROR_SCHEMA, body);
    }

    public static String newId() {
        return "e-" + UUID.randomUUID();
    }

    public Optional<Aspect> aspect(String name) {
        return Optional.ofNullable(aspects.get(name));
    }

    /** The primary aspect: what the envelope is for (what is asked, or the result or error). Every request and reply has one. */
    public Aspect primary() {
        return aspect(PRIMARY_ASPECT).orElseThrow(() -> new EnvelopeException("envelope " + id + " has no primary aspect"));
    }

    /** The ids this envelope follows from, from its causation aspect; empty if it has none. */
    public List<String> causedBy() {
        List<String> ids = new ArrayList<>();
        aspect(CAUSATION).map(a -> a.body().path("causedBy")).ifPresent(n -> n.forEach(id -> ids.add(id.asText())));
        return List.copyOf(ids);
    }

    /** True if the primary aspect is an error, under any version of the error schema. */
    public boolean isError() {
        return aspect(PRIMARY_ASPECT).map(a -> ANY_ERROR.matches(a.schema())).orElse(false);
    }

    /** The reason, if the primary aspect is an error. */
    public Optional<String> errorReason() {
        return isError() ? Optional.of(primary().body().path("error").asText()) : Optional.empty();
    }

    private static Map<String, Aspect> standard(Aspect primary, List<String> causedBy) {
        Map<String, Aspect> aspects = new LinkedHashMap<>();
        aspects.put(PRIMARY_ASPECT, primary);
        aspects.put(CAUSATION, causation(causedBy));
        return aspects;
    }

    private static Aspect causation(List<String> ids) {
        ObjectNode body = JsonNodeFactory.instance.objectNode();
        var array = body.putArray("causedBy");
        ids.forEach(array::add);
        return new Aspect(CAUSATION_SCHEMA, body);
    }

    /** This envelope with one more aspect (or {@code name} replaced): the same id and purpose. */
    public Envelope with(String name, Aspect aspect) {
        Map<String, Aspect> more = new LinkedHashMap<>(aspects);
        more.put(name, aspect);
        return new Envelope(id, purpose, more);
    }

    /** Convenience for building an aspect's body. */
    public static ObjectNode body() {
        return JsonNodeFactory.instance.objectNode();
    }
}
