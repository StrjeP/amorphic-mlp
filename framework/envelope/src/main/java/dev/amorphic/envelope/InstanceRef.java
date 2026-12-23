package dev.amorphic.envelope;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.addressing.Instance;
import java.util.Objects;
import java.util.Optional;

/**
 * An instance as written down (spec 03, section 5): its address and the address it {@code realises}. Since
 * {@code pkg:schema/instance@1.1} it is written
 *
 * <pre>{ "address": "pkg:instance/greeter-1", "realises": "pkg:amorphic/greeter@1.0?lang=java" }</pre>
 *
 * <p>a part's host being in its address. The 1.0 form, {@code identity} with a separate {@code host}, is still read,
 * so a record made before reads as the same instance. {@link #identity()} is the name as it was given, plain or an
 * address; {@link #address()} is the one to compare, and two refs are equal when their addresses and what they
 * realise are.
 *
 * <p>It is also the body of the {@value #ASPECT} aspect a reply may carry, saying who answered.
 */
public record InstanceRef(String identity, Address realises, String host) {

    public static final Address SCHEMA = Address.parse("pkg:schema/instance@1.1");
    /** The form written before instances had addresses: {@code identity}, {@code realises}, {@code host}. */
    public static final Address SCHEMA_1_0 = Address.parse("pkg:schema/instance@1.0");
    public static final String ASPECT = "instance";

    public InstanceRef {
        if (identity == null || identity.isBlank()) {
            throw new EnvelopeException("an instance needs an identity");
        }
        if (realises == null) {
            throw new EnvelopeException("instance " + identity + " must say which address it realises");
        }
        if (host != null && host.isBlank()) {
            host = null;
        }
        try {
            Address name = Instance.name(identity);
            String named = name.qualifier(Instance.HOST).orElse(null);
            String given = host == null ? null : Instance.name(host).name();
            if (named != null && given != null && !named.equals(given)) {
                throw new EnvelopeException("instance " + identity + " names its host as " + named + ", but says "
                        + host);
            }
        } catch (AddressException e) {
            throw new EnvelopeException("instance " + identity + " can't be read as an instance's name: "
                    + e.getMessage());
        }
    }

    public static InstanceRef of(Instance instance) {
        return new InstanceRef(instance.identity(), instance.realises(),
                instance.hostInstance().map(Instance::identity).orElse(null));
    }

    /** {@code pkg:instance/<name>}, with {@code ?host=} for a part, however the name was written. */
    public Address address() {
        Address name = Instance.name(identity);
        return host == null || name.qualifier(Instance.HOST).isPresent() ? name
                : name.with(Instance.HOST, Instance.name(host).name());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof InstanceRef other && address().equals(other.address()) && realises.equals(other.realises);
    }

    @Override
    public int hashCode() {
        return Objects.hash(address(), realises);
    }

    /** The 1.1 form. */
    public ObjectNode json() {
        ObjectNode o = JsonNodeFactory.instance.objectNode();
        o.put("address", address().toString());
        o.put("realises", realises.toString());
        return o;
    }

    /** Either form: {@code address} (1.1), or {@code identity} and {@code host} (1.0). */
    public static InstanceRef read(JsonNode node) {
        if (node == null || !node.isObject()) {
            throw new EnvelopeException("an instance is a JSON object with an address and what it realises");
        }
        String named = node.hasNonNull("address") ? node.get("address").asText() : node.path("identity").asText(null);
        JsonNode host = node.get("host");
        Address realises;
        try {
            realises = Address.parse(node.path("realises").asText(""));
        } catch (AddressException e) {
            throw new EnvelopeException("instance " + (named == null ? "?" : named)
                    + " realises an address that can't be read: " + e.getMessage());
        }
        if (named != null && named.startsWith("pkg:")) {
            try {
                return new InstanceRef(named, realises, Instance.name(named).qualifier(Instance.HOST).orElse(null));
            } catch (AddressException e) {
                throw new EnvelopeException("instance " + named + " can't be read: " + e.getMessage());
            }
        }
        return new InstanceRef(named, realises, host == null || host.isNull() ? null : host.asText());
    }

    /** The aspect saying this instance answered. */
    public Aspect aspect() {
        return new Aspect(SCHEMA, json());
    }

    /** Who answered, if the envelope says. */
    public static Optional<InstanceRef> from(Envelope envelope) {
        return envelope.aspect(ASPECT).map(a -> read(a.body()));
    }
}
