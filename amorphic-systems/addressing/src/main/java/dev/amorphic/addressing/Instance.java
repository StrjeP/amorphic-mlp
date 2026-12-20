package dev.amorphic.addressing;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A manifestation: one specific thing that exists, "it is the" (spec 01, section 8). It has its own identity,
 * points to the logical {@link Address} it realises, and may run inside a host, which is an instance too.
 *
 * <p>The identity is stamped on when the instance is made and kept through new handles, like a car's VIN
 * through new number plates. Where it can be reached now (a binding) is a handle, kept beside it.
 *
 * <p>An instance is named by an address of its own kind, {@code pkg:instance/<name>}, and a part inside a host by
 * {@code pkg:instance/<part>?host=<host's name>} ({@link #address()}). Names written before that were plain, and are
 * still read: {@code java-pricing-v1.1} is {@code pkg:instance/java-pricing-v1.1}, and {@code demo-app/greeter} is
 * {@code pkg:instance/greeter?host=demo-app} ({@link #name(String)}). Parts go one level deep: a host has no host.
 */
public record Instance(String identity, Address realises, Instance host) {

    /** The kind of address that names an instance. Nothing in a catalogue has it. */
    public static final String KIND = "instance";
    /** The qualifier that names a part's host. */
    public static final String HOST = "host";

    public Instance {
        if (identity == null || identity.isBlank()) {
            throw new AddressException("an instance needs an identity");
        }
        Objects.requireNonNull(realises, "an instance must say which address it realises");
        Address name = name(identity);
        if (host != null) {
            if (host.host() != null) {
                throw new AddressException("a part can't run inside a part: " + identity + " is in "
                        + host.identity() + ", which is in " + host.host().identity());
            }
            String hostName = host.address().name();
            if (name.qualifier(HOST).filter(h -> !h.equals(hostName)).isPresent()) {
                throw new AddressException(identity + " names its host as " + name.qualifier(HOST).orElseThrow()
                        + ", but it runs in " + hostName);
            }
        }
    }

    /** A built artefact, such as a jar or an image: its identity is its content hash. */
    public static Instance artefact(Address realises, String hash) {
        return new Instance(hash, realises, null);
    }

    /**
     * A running service. Its identity is assigned when it is deployed: a restart keeps it, while deploying
     * a new artefact makes a new instance.
     */
    public static Instance deployed(Address realises, String deploymentId, Instance host) {
        return new Instance(deploymentId, realises, host);
    }

    /**
     * A part inside a host, such as an in-process module. A host named by its address gives a part named by its own,
     * {@code pkg:instance/<part>?host=<host's name>}; a host with a plain name gives the form written before,
     * {@code <host>/<part>}, so a demo that still names plainly records what it always did.
     */
    public static Instance part(Instance host, String partName, Address realises) {
        // Checked here as well as by the record, so the message names the part rather than a path.
        if (host != null && host.host() != null) {
            throw new AddressException("a part can't run inside a part: " + partName + " would be in "
                    + host.identity() + ", which is in " + host.host().identity());
        }
        Objects.requireNonNull(host, "a part needs a host");
        if (partName == null || partName.isBlank()) {
            throw new AddressException("a part needs a name");
        }
        String identity = host.identity().startsWith("pkg:")
                ? Address.of(KIND, partName).with(HOST, host.address().name()).toString()
                : host.identity() + "/" + partName;
        return new Instance(identity, realises, host);
    }

    public Optional<Instance> hostInstance() {
        return Optional.ofNullable(host);
    }

    /**
     * This instance's address: {@code pkg:instance/<name>}, with {@code ?host=<host's name>} for a part. A part whose
     * identity doesn't name its host (a plain name, given its host beside it) gets the host from {@link #host()}.
     */
    public Address address() {
        Address name = name(identity);
        return host == null || name.qualifier(HOST).isPresent() ? name : name.with(HOST, host.address().name());
    }

    /** A part's name, which carries its version, so two versions inside one host are two parts: {@code greeter-1.1}. */
    public static String partName(Address realises) {
        return realises.name() + realises.version().map(v -> "-" + v).orElse("");
    }

    /**
     * Reads an instance's name, written either way: an address ({@code pkg:instance/greeter-1?host=front-desk}) or a
     * plain name as it was written before ({@code greeter-1}, or {@code front-desk/greeter} for a part). Both come back
     * as the address, so a name recorded either way compares equal to the other. A part inside a part is refused.
     */
    public static Address name(String text) {
        if (text == null || text.isBlank()) {
            throw new AddressException("an instance needs a name");
        }
        if (text.startsWith("pkg:")) {
            Address address = Address.parse(text);
            if (!KIND.equals(address.kind())) {
                throw new AddressException(text + " is a pkg:" + address.kind() + " address; an instance is named "
                        + "pkg:" + KIND + "/<name>");
            }
            if (address.version().isPresent() || address.range().isPresent()
                    || !Set.of(HOST).containsAll(address.qualifiers().keySet())) {
                throw new AddressException("an instance is named pkg:" + KIND + "/<name>, with ?" + HOST
                        + "=<host> for a part, and nothing else; got " + text);
            }
            address.qualifier(HOST).ifPresent(host -> {
                if (host.isBlank() || host.contains("/") || host.contains(":")) {
                    throw new AddressException("a part's host is named by its name alone, and has no host of its "
                            + "own (a part can't run inside a part); got " + text);
                }
            });
            return address;
        }
        String[] parts = text.split("/", -1);
        if (parts.length > 2) {
            throw new AddressException("a part can't run inside a part: " + text);
        }
        if (parts.length == 2) {
            if (parts[0].isBlank() || parts[1].isBlank()) {
                throw new AddressException("a part is written <host>/<part>; got " + text);
            }
            return Address.of(KIND, parts[1]).with(HOST, parts[0]);
        }
        return Address.of(KIND, text);
    }

    /** Whether two names, written either way, name the same instance. */
    public static boolean same(String one, String other) {
        return name(one).equals(name(other));
    }
}
