package dev.amorphic.inventory;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.Catalogue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The declared instances (instances.yaml), the inventory's half of the catalogue (spec 03, section 5). The system
 * allocates an identity when it declares an instance, ahead of it appearing: each entry is an instance's address
 * ({@code address: pkg:instance/<name>}, or {@code identity:} with a plain name, as written before), the address it
 * realises, and its handle (how it is reached now). Two instances can share a handle at different times.
 */
public record Instances(List<Declared> declared) {

    /** Nothing is declared. */
    public static final Instances NONE = new Instances(List.of());

    /** One declared instance. {@code handle} is a binding URL, or null for one that isn't reached remotely. */
    public record Declared(String identity, Address realises, String handle) {

        /** {@code pkg:instance/<name>}, however it was declared. */
        public Address address() {
            return Instance.name(identity);
        }
    }

    public Instances {
        declared = List.copyOf(declared);
    }

    public static Instances load(Path path) {
        JsonNode root;
        try {
            root = new ObjectMapper(new YAMLFactory()).configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true)
                    .readTree(Files.readString(path));
        } catch (NoSuchFileException e) {
            throw new IllegalArgumentException("cannot read instances " + path + ": file not found", e);
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot read instances " + path + ": " + e.getMessage(), e);
        }
        if (root == null || !root.path("instances").isArray()) {
            throw new IllegalArgumentException("instances " + path + " has no 'instances' list");
        }
        List<Declared> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonNode n : root.path("instances")) {
            if (n.has("address") && n.has("identity")) {
                throw new IllegalArgumentException("instances " + path + ": " + n.get("address").asText()
                        + " says both address and identity; say address alone");
            }
            String identity = (n.has("address") ? n.path("address") : n.path("identity")).asText("");
            if (identity.isBlank()) {
                throw new IllegalArgumentException("instances " + path + ": every instance needs an address");
            }
            Address name;
            try {
                name = Instance.name(identity);
            } catch (AddressException e) {
                throw new IllegalArgumentException("instances " + path + ": " + e.getMessage(), e);
            }
            if (!seen.add(name.toString())) {
                throw new IllegalArgumentException("instances " + path + ": " + identity + " is declared twice");
            }
            Address realises;
            try {
                realises = Address.parse(n.path("realises").asText(""));
            } catch (AddressException e) {
                throw new IllegalArgumentException("instances " + path + ": " + identity + " realises an address that can't be read: "
                        + e.getMessage(), e);
            }
            String handle = n.hasNonNull("handle") ? trim(n.get("handle").asText()) : null;
            out.add(new Declared(identity, realises, handle));
        }
        return new Instances(out);
    }

    /** The instance declared with this name, written either way. */
    public Optional<Declared> identity(String identity) {
        Address name = Instance.name(identity);
        return declared.stream().filter(d -> d.address().equals(name)).findFirst();
    }

    /** What is declared to realise {@code address} at {@code handle}, if anything. */
    public Optional<Declared> at(String handle, Address address) {
        String h = trim(handle);
        return declared.stream().filter(d -> h.equals(d.handle()) && d.realises().equals(address)).findFirst();
    }

    /**
     * Every web address {@code version} may be reached at (spec 10, section 3): the handle of each instance declared to
     * realise it. A version says what something is, and an instance says where, so one version may be in several places.
     * If no instance of it is declared with a handle, it is the address in the version's own entry, as was written
     * before. Empty if it can't run as a service, or nobody has said where.
     */
    public List<String> addresses(Catalogue.Version version) {
        if (!version.allows("remote")) {
            return List.of();
        }
        List<String> handles = declared.stream()
                .filter(d -> d.handle() != null && d.realises().equals(version.address())).map(Declared::handle)
                .distinct().toList();
        if (!handles.isEmpty()) {
            return handles;
        }
        return version.service() == null || version.service().url() == null ? List.of() : List.of(version.service().url());
    }

    static String trim(String url) {
        return url == null ? null : url.replaceAll("/+$", "");
    }
}
