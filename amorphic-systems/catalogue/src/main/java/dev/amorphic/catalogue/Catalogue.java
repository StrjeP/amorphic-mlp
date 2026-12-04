package dev.amorphic.catalogue;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Candidate;
import dev.amorphic.addressing.Preference;
import dev.amorphic.addressing.Resolution;
import dev.amorphic.addressing.Resolver;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.composer.Recipe;
import dev.amorphic.envelope.Schemas;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.Contract;
import dev.amorphic.planner.Problem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * The catalogue's content (spec 05): every version of every capability and piece of tooling, where it may run and
 * how it is reached, the outcomes callers can ask for with the recipe for each (spec 04), and the schemas their
 * envelopes use (spec 02), each with its content.
 *
 * <p>The store (catalogue.yaml) and the wire carry the same content as a JSON tree ({@link #tree(Path)}), read back
 * by {@link #fromTree}, so a catalogue read from a file and one read from a service are the same.
 */
public record Catalogue(Map<String, Capability> capabilities, List<Recipe> outcomes, List<Schema> schemas,
        @JsonProperty("accept-undeclared") Boolean acceptUndeclared) {

    public Catalogue {
        outcomes = outcomes == null ? List.of() : List.copyOf(outcomes);
        schemas = schemas == null ? List.of() : List.copyOf(schemas);
    }

    public Catalogue(Map<String, Capability> capabilities, List<Schema> schemas, Boolean acceptUndeclared) {
        this(capabilities, List.of(), schemas, acceptUndeclared);
    }

    public Catalogue(Map<String, Capability> capabilities, List<Schema> schemas) {
        this(capabilities, schemas, null);
    }

    public Catalogue(Map<String, Capability> capabilities) {
        this(capabilities, List.of());
    }

    /**
     * Whether something may answer without being declared first (spec 03, section 5). If so, it is recorded as
     * undeclared; if not, routing to it is refused. Off unless the catalogue says {@code accept-undeclared: true}.
     */
    public boolean acceptsUndeclared() {
        return Boolean.TRUE.equals(acceptUndeclared);
    }

    /** {@code kind} is "capability" (routed business work) or "tooling" (catalogue, inventory, governor). */
    public record Capability(String kind, String description, List<Version> versions) {
        public boolean isTooling() {
            return "tooling".equals(kind);
        }
    }

    /**
     * {@code planned} is set for a version that isn't built yet, saying when it is due. {@code access} says how a
     * remote version is reached: it speaks the envelope, or it is wrapped by an adapter. {@code contract}, when
     * written, says what the version requires and ensures; a version with one is an action the planner can use.
     * {@code visibility} says who may have it and for what ({@code stage}: private, shadow, canary or everyone, and
     * {@code callers}); a version that doesn't say is for everyone.
     */
    public record Version(Address address, List<String> locations, Service service, String withdrawn, String planned,
            Access access, Contract contract, Visibility visibility) implements Candidate {

        public Version {
            visibility = visibility == null ? Visibility.EVERYONE : visibility;
        }

        public Version(Address address, List<String> locations, Service service, String withdrawn, String planned,
                Access access, Contract contract) {
            this(address, locations, service, withdrawn, planned, access, contract, null);
        }

        public Version(Address address, List<String> locations, Service service, String withdrawn, String planned,
                Access access) {
            this(address, locations, service, withdrawn, planned, access, null);
        }

        public Version(Address address, List<String> locations, Service service, String withdrawn, String planned) {
            this(address, locations, service, withdrawn, planned, null);
        }

        /** This version as the planner sees it, if it has a contract. */
        public Optional<Action> action() {
            return contract == null ? Optional.empty()
                    : Optional.of(new Action(address, contract, Optional.ofNullable(isWithdrawn() ? withdrawn : null),
                            isPlanned()));
        }

        @Override
        public boolean isWithdrawn() {
            return withdrawn != null && !withdrawn.isBlank();
        }

        @Override
        public boolean isPlanned() {
            return planned != null && !planned.isBlank();
        }

        public boolean allows(String bindingType) {
            return locations != null && locations.contains(bindingType);
        }
    }

    public record Service(String name, String url) {}

    /** How a version is reached (spec 02, section 7): {@value #ENVELOPE}, or through an {@value #ADAPTER}. */
    public record Access(String via, Adapter adapter) {
        public static final String ENVELOPE = "envelope";
        public static final String ADAPTER = "adapter";

        public Access {
            if (!ENVELOPE.equals(via) && !ADAPTER.equals(via)) {
                throw new IllegalArgumentException("access via '" + via + "' is not known (expected " + ENVELOPE
                        + " or " + ADAPTER + ")");
            }
            if (ADAPTER.equals(via) && adapter == null) {
                throw new IllegalArgumentException("access via adapter needs an 'adapter' saying how to map the envelope");
            }
        }

        public boolean viaAdapter() {
            return ADAPTER.equals(via);
        }
    }

    /**
     * How an adapter maps an envelope onto a plain API: the method and path, which fields of the primary aspect
     * become query parameters ({@code query}: field to parameter), which response fields become the reply's primary
     * aspect ({@code reply}: response field to field), and that aspect's schema.
     */
    public record Adapter(String method, String path, Map<String, String> query, Map<String, String> reply,
            Address schema) {}

    /**
     * A schema: an addressed asset (spec 02, section 8). {@code file} is where the store keeps it, relative to the
     * catalogue; {@code content} is its text, filled in when the store is read, so a reader needs nothing else. The
     * framework's own schemas are built in and read from its jar.
     */
    public record Schema(Address address, String file, String content) implements Candidate {
        static final String BUILT_IN = "built-in";

        public Schema(Address address, String file) {
            this(address, file, null);
        }

        @Override
        public boolean isWithdrawn() {
            return false;
        }

        @Override
        public boolean isPlanned() {
            return false;
        }

        public boolean isBuiltIn() {
            return BUILT_IN.equals(file);
        }

        /** The schema's text. */
        public String text() {
            if (isBuiltIn()) {
                return Schemas.read(address);
            }
            if (content == null) {
                throw new IllegalArgumentException("schema " + address + " came without its content");
            }
            return content;
        }
    }

    /**
     * Reads each address, and each contract clause ({@code <schema> [is <condition>]}), when the catalogue loads, so
     * a bad one fails the load.
     */
    private static final SimpleModule ADDRESSES = new SimpleModule()
            .addDeserializer(Address.class, new JsonDeserializer<>() {
                @Override
                public Address deserialize(JsonParser p, DeserializationContext ctx) throws IOException {
                    return Address.parse(p.getValueAsString());
                }
            })
            .addDeserializer(Clause.class, new JsonDeserializer<>() {
                @Override
                public Clause deserialize(JsonParser p, DeserializationContext ctx) throws IOException {
                    return Clause.parse(p.getValueAsString());
                }
            })
            .addDeserializer(Visibility.class, new JsonDeserializer<>() {
                @Override
                public Visibility deserialize(JsonParser p, DeserializationContext ctx) throws IOException {
                    return visibility(p.readValueAsTree());
                }
            });

    /** {@code { stage: private|shadow|canary|everyone, callers: [ ... ] }}; nothing else. */
    static Visibility visibility(JsonNode node) {
        if (!(node instanceof ObjectNode o) || !o.has("stage")) {
            throw new IllegalArgumentException("a visibility is { stage: private|shadow|canary|everyone, callers: [...] }"
                    + "; got " + node);
        }
        o.fieldNames().forEachRemaining(f -> {
            if (!f.equals("stage") && !f.equals("callers")) {
                throw new IllegalArgumentException("a visibility has a stage and callers, not '" + f + "'");
            }
        });
        Visibility.Stage stage;
        try {
            stage = Visibility.Stage.valueOf(o.get("stage").asText().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("visibility stage '" + o.get("stage").asText()
                    + "' is not known (expected private, shadow, canary or everyone)");
        }
        java.util.Set<String> callers = new java.util.LinkedHashSet<>();
        JsonNode list = o.get("callers");
        if (list != null && !list.isNull()) {
            if (!list.isArray()) {
                throw new IllegalArgumentException("visibility callers are a list; got " + list);
            }
            list.forEach(c -> callers.add(c.asText()));
        }
        return new Visibility(stage, callers);
    }

    /** Refuses a key given twice, so a contract field named twice can't silently lose a clause. */
    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory())
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    private static final ObjectMapper READER = new ObjectMapper()
            .registerModule(ADDRESSES)
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);

    /** Reads the store and returns its content. A bad file fails the load. */
    public static Catalogue load(Path path) {
        return fromTree(tree(path), path.toString());
    }

    /**
     * The store's content as a JSON tree, with each listed schema's text added as {@code content}, so the tree is the
     * whole catalogue. A missing schema file fails the read.
     */
    public static ObjectNode tree(Path path) {
        JsonNode read;
        try {
            read = YAML.readTree(Files.readString(path));
        } catch (java.nio.file.NoSuchFileException e) {
            throw new IllegalArgumentException("cannot read catalogue " + path + ": file not found", e);
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot read catalogue " + path + ": " + e.getMessage(), e);
        }
        if (!(read instanceof ObjectNode tree)) {
            throw new IllegalArgumentException("catalogue " + path + " is empty or not a mapping");
        }
        Path dir = path.toAbsolutePath().getParent();
        for (JsonNode s : tree.path("schemas")) {
            if (!s.hasNonNull("address") || !s.hasNonNull("file") || !(s instanceof ObjectNode schema)) {
                throw new IllegalArgumentException("catalogue " + path + ": every schema needs an address and a file");
            }
            Path file = dir.resolve(s.get("file").asText()).normalize();
            try {
                schema.put("content", Files.readString(file));
            } catch (IOException e) {
                throw new IllegalArgumentException("catalogue " + path + ": schema " + s.get("address").asText()
                        + " points to " + s.get("file").asText() + ", which doesn't exist");
            }
        }
        return tree;
    }

    /** The catalogue in {@code tree} (from {@link #tree(Path)}, or from the wire). {@code where} names it in errors. */
    public static Catalogue fromTree(JsonNode tree, String where) {
        Catalogue c;
        try {
            c = READER.treeToValue(tree, Catalogue.class);
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalArgumentException("cannot read catalogue " + where + ": " + e.getMessage(), e);
        }
        if (c == null || c.capabilities() == null) {
            throw new IllegalArgumentException("catalogue " + where + " has no 'capabilities'");
        }
        for (Schema s : c.schemas()) {
            if (s.address() == null || s.content() == null) {
                throw new IllegalArgumentException("catalogue " + where + ": schema " + s.address() + " has no content");
            }
        }
        List<String> broken = Problem.contractFaults(c.actions());
        if (!broken.isEmpty()) {
            throw new IllegalArgumentException("catalogue " + where + ": versions break the contracts of earlier ones"
                    + " (a later version within a major must require no more and ensure no less; withdraw it, or"
                    + " make it a new major): " + String.join("; ", broken));
        }
        return c;
    }

    /** The capabilities and tooling of {@code whole}, without its outcomes and schemas (spec 05, section 11). */
    public static Catalogue listingOf(Catalogue whole) {
        return new Catalogue(whole.capabilities(), List.of(), List.of(), whole.acceptUndeclared());
    }

    /**
     * Every address the catalogue holds: each version, outcome and schema. The catalogue is append only (spec 05),
     * so a new version of it must still hold all of these.
     */
    public Set<Address> addresses() {
        Set<Address> all = new LinkedHashSet<>();
        capabilities.values().forEach(c -> {
            if (c.versions() != null) {
                c.versions().forEach(v -> all.add(v.address()));
            }
        });
        outcomes.forEach(o -> all.add(o.address()));
        schemas.forEach(s -> all.add(s.address()));
        return all;
    }

    /** Every catalogued version with a contract, as the planner sees it: the actions a plan can be made of. */
    public List<Action> actions() {
        List<Action> out = new ArrayList<>();
        capabilities.values().forEach(c -> {
            if (c.versions() != null) {
                c.versions().forEach(v -> v.action().ifPresent(out::add));
            }
        });
        return out;
    }

    /** Each version's contract, by address. A published contract is part of its version: it never changes. */
    public Map<Address, Contract> contracts() {
        Map<Address, Contract> out = new LinkedHashMap<>();
        actions().forEach(a -> out.put(a.address(), a.contract()));
        return out;
    }

    /**
     * Chooses the schema a request asks for, among those listed and the framework's own, by the same best match as
     * versions (spec 01).
     */
    public Resolution<Schema> schema(Address request) {
        List<Schema> all = Stream.concat(schemas.stream(),
                Schemas.BUILT_IN.keySet().stream().map(a -> new Schema(a, Schema.BUILT_IN))).toList();
        return Resolver.resolve(request, all, Preference.HIGHEST_VERSION);
    }

    public String kind(String capability) {
        Capability c = capabilities.get(capability);
        return c == null || c.kind() == null ? "capability" : c.kind();
    }

    public List<Version> versions(String capability) {
        Capability c = capabilities.get(capability);
        return c == null || c.versions() == null ? List.of() : c.versions();
    }

    public Optional<Version> find(String capability, Address address) {
        return versions(capability).stream().filter(v -> v.address().equals(address)).findFirst();
    }

    /**
     * Chooses the catalogued version a request asks for (spec 01, best match): the highest that matches, skipping
     * withdrawn and planned versions unless one is asked for exactly.
     */
    public Resolution<Version> resolve(Address request) {
        return resolve(request, v -> true);
    }

    /** As {@link #resolve(Address)}, among only the versions that meet the caller's own condition. */
    public Resolution<Version> resolve(Address request, Predicate<Version> where) {
        return resolve(request, where, null, Visibility.Use.SERVE);
    }

    /**
     * As {@link #resolve(Address, Predicate)}, for {@code caller} (an identity, or null) asking for a version to
     * {@code use}: a version whose visibility doesn't allow that is not a match (spec 01; see {@link Visibility}).
     */
    public Resolution<Version> resolve(Address request, Predicate<Version> where, String caller,
            Visibility.Use use) {
        Collection<Version> all = capabilities.values().stream()
                .flatMap(c -> c.versions() == null ? Stream.<Version>empty() : c.versions().stream())
                .filter(where)
                .toList();
        return Resolver.resolve(request, all, Preference.HIGHEST_VERSION, caller, use);
    }
}
