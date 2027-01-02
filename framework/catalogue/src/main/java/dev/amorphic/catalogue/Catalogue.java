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
import dev.amorphic.planner.Cost;
import dev.amorphic.planner.Fusion;
import dev.amorphic.planner.Problem;
import java.io.IOException;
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
 * <p>This is the typed view of the catalogue's entries ({@link Entries}): the store and the wire carry entries made of
 * aspects (spec 05, section 16), and every reader works with what they say through this.
 */
public record Catalogue(Map<String, Capability> capabilities, List<Recipe> outcomes, List<Schema> schemas,
        @JsonProperty("accept-undeclared") Boolean acceptUndeclared, List<Template> templates) {

    public Catalogue {
        outcomes = outcomes == null ? List.of() : List.copyOf(outcomes);
        schemas = schemas == null ? List.of() : List.copyOf(schemas);
        templates = templates == null ? List.of() : List.copyOf(templates);
    }

    public Catalogue(Map<String, Capability> capabilities, List<Recipe> outcomes, List<Schema> schemas,
            Boolean acceptUndeclared) {
        this(capabilities, outcomes, schemas, acceptUndeclared, List.of());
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

    /**
     * How long things of one technology may take to start, and to come back once lost, and what to do if they don't
     * (spec 07, section 5). {@code starting} and {@code comingBack} are expectations, as the entry has them. {@code runs}
     * is the location (remote, local) whose versions get it unless they name another; null if they must name it.
     */
    public record Template(Address address, String description, String runs, JsonNode starting,
            @JsonProperty("coming-back") JsonNode comingBack) {}

    /**
     * {@code kind} is "capability" (routed business work) or "tooling" (catalogue, inventory, governor). {@code versions}
     * are those that can run, and {@code specs} say what a version has to do, whoever builds it.
     */
    public record Capability(String kind, String description, List<Version> versions, List<Spec> specs) {

        public Capability {
            specs = specs == null ? List.of() : List.copyOf(specs);
        }

        public Capability(String kind, String description, List<Version> versions) {
            this(kind, description, versions, null);
        }

        public boolean isTooling() {
            return "tooling".equals(kind);
        }
    }

    /**
     * What a version has to do, apart from any build of it: in words, and as a contract. A build that gives no contract of
     * its own has this one. It isn't a {@link Candidate}, since there is nothing to send a request to. {@code deprecated}
     * is set once it has a known problem, and {@code withdrawn} once nothing built for it may be used; both pass to each
     * build of it. {@code cases}, where there are any, are the test cases that show whether a build meets it, as the entry
     * has them.
     */
    public record Spec(Address address, String description, Contract contract, JsonNode cases, Deprecated deprecated,
            String withdrawn) {
        public boolean isWithdrawn() {
            return withdrawn != null && !withdrawn.isBlank();
        }
    }

    /** What is wrong with a specification, and the one to use instead. */
    public record Deprecated(String why, Address use) {}

    /**
     * {@code planned} is set for a version that isn't built yet, saying when it is due. {@code access} says how a
     * remote version is reached: it speaks the envelope, or it is wrapped by an adapter. {@code contract}, when
     * written, says what the version requires and ensures; a version with one is an action the planner can use.
     * {@code visibility} says who may have it and for what ({@code stage}: private, shadow, canary or everyone, and
     * {@code callers}); a version that doesn't say is for everyone. {@code cost} and {@code fusion}, where a catalogue
     * adds those aspects, say what one step costs and how it can share a pass with others ({@link Fusion}).
     * {@code template} names the template it uses, whichever way it runs; null for the one of where it runs.
     * {@code otherWays} are the ways to call it besides {@code access}, which is the usual one ({@link #everyWay}).
     * {@code deprecated} is its specification's, if that has a known problem.
     */
    public record Version(Address address, List<String> locations, Service service, String withdrawn, String planned,
            Access access, Contract contract, Visibility visibility, Cost cost, Fusion fusion,
            Address template, @JsonProperty(Aspects.OTHER_WAYS) List<Access> otherWays,
            Deprecated deprecated) implements Candidate {

        public Version(Address address, List<String> locations, Service service, String withdrawn, String planned,
                Access access, Contract contract, Visibility visibility, Cost cost, Fusion fusion, Address template,
                List<Access> otherWays) {
            this(address, locations, service, withdrawn, planned, access, contract, visibility, cost, fusion, template,
                    otherWays, null);
        }

        public Version(Address address, List<String> locations, Service service, String withdrawn, String planned,
                Access access, Contract contract, Visibility visibility, Cost cost, Fusion fusion, Address template) {
            this(address, locations, service, withdrawn, planned, access, contract, visibility, cost, fusion, template,
                    null);
        }

        public Version(Address address, List<String> locations, Service service, String withdrawn, String planned,
                Access access, Contract contract, Visibility visibility, Cost cost, Fusion fusion) {
            this(address, locations, service, withdrawn, planned, access, contract, visibility, cost, fusion, null);
        }

        public Version(Address address, List<String> locations, Service service, String withdrawn, String planned,
                Access access, Contract contract, Visibility visibility, Cost cost) {
            this(address, locations, service, withdrawn, planned, access, contract, visibility, cost, null);
        }

        public Version {
            visibility = visibility == null ? Visibility.EVERYONE : visibility;
            cost = cost == null ? Cost.NONE : cost;
            otherWays = otherWays == null ? List.of() : List.copyOf(otherWays);
            if (access != null && otherWays.contains(access)) {
                throw new IllegalArgumentException(address + " gives its access again as one of its other ways");
            }
        }

        /** Every way to call it across the network, the usual one first; empty if the catalogue doesn't say. */
        public List<Access> everyWay() {
            return java.util.stream.Stream.concat(java.util.stream.Stream.ofNullable(access), otherWays.stream()).toList();
        }

        public Version(Address address, List<String> locations, Service service, String withdrawn, String planned,
                Access access, Contract contract, Visibility visibility) {
            this(address, locations, service, withdrawn, planned, access, contract, visibility, null);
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

        /** This version with what its specification says, where it doesn't say so itself. */
        private Version from(Spec spec) {
            String gone = isWithdrawn() || !spec.isWithdrawn() ? withdrawn
                    : "version " + address.version().orElseThrow() + " of it was withdrawn: " + spec.withdrawn();
            return new Version(address, locations, service, gone, planned, access, contract == null ? spec.contract()
                    : contract, visibility, cost, fusion, template, otherWays, spec.deprecated());
        }

        /**
         * This version, when it has been shown to meet a specification that isn't deprecated. What was missing from the one
         * it was built for isn't missing from this build.
         */
        private Version notDeprecated() {
            return deprecated == null ? this : new Version(address, locations, service, withdrawn, planned, access, contract,
                    visibility, cost, fusion, template, otherWays, null);
        }

        @Override
        public Optional<String> deprecation() {
            return deprecated == null ? Optional.empty() : Optional.of("was built for version "
                    + address.version().orElseThrow() + ", which is deprecated: " + deprecated.why() + " Use version "
                    + deprecated.use().version().orElseThrow() + " instead.");
        }

        /** This version as the planner sees it, if it has a contract. */
        public Optional<Action> action() {
            return contract == null ? Optional.empty()
                    : Optional.of(new Action(address, contract, Optional.ofNullable(isWithdrawn() ? withdrawn : null),
                            isPlanned(), cost, fusion, deprecated != null));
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

    /**
     * Where a version's one service is. This belongs to an instance, and not to the version (spec 10, section 3): it is
     * only used for a version with no declared instance, as catalogues were written before.
     */
    public record Service(String name, String url) {}

    /** How a version is reached (spec 02, section 7): {@value #ENVELOPE}, or through an {@value #ADAPTER}. */
    public record Access(String via, Adapter adapter) {
        public static final String ENVELOPE = "envelope";
        public static final String ADAPTER = "adapter";
        /** What a caller of a plain web API speaks. */
        public static final String REST = "rest";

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

        /**
         * What a caller has to speak to call it this way: {@value #ENVELOPE}, or {@value #REST}. An adapter lets a caller
         * with an envelope use a plain web API, so whoever speaks REST can call that API without one.
         */
        public String speaks() {
            return viaAdapter() ? REST : ENVELOPE;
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

    /** How something is called, as an entry says it. */
    static Access access(JsonNode node) {
        try {
            return READER.treeToValue(node, Access.class);
        } catch (IOException e) {
            throw new IllegalArgumentException("an access can't be read: " + e.getMessage(), e);
        }
    }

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

    private static final ObjectMapper READER = new ObjectMapper()
            .registerModule(ADDRESSES)
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);

    /** Reads the store, a log of changes ({@link CatalogueLog}), and returns its content as of now. A bad store fails. */
    public static Catalogue load(Path path) {
        return CatalogueLog.read(path).fold(Address.of("amorphic", "catalogue")).catalogue();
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
        Map<String, Address> forWhere = new LinkedHashMap<>();
        for (Template t : c.templates()) {
            Address other = t.runs() == null ? null : forWhere.put(t.runs(), t.address());
            if (other != null) {
                throw new IllegalArgumentException("catalogue " + where + ": " + other + " and " + t.address()
                        + " are both for what runs " + t.runs() + "; only one can be, and a version may name the other");
            }
        }
        Catalogue read = new Catalogue(fromSpecs(c.capabilities()), c.outcomes(), c.schemas(), c.acceptUndeclared(),
                c.templates());
        // Specifications first, so that a build with a contract of its own is held to what its version has to do. The rest
        // have their specification's, which needn't be checked again for each.
        List<Action> said = new ArrayList<>();
        c.capabilities().values().forEach(cap -> cap.specs().stream()
                .filter(s -> s.contract() != null && !s.isWithdrawn())
                .forEach(s -> said.add(Action.of(s.address().toString(), s.contract()))));
        Set<Address> ownContract = new java.util.HashSet<>();
        c.actions().forEach(a -> ownContract.add(a.address()));
        read.actions().stream().filter(a -> ownContract.contains(a.address())).forEach(said::add);
        List<String> broken = Problem.contractFaults(said);
        if (!broken.isEmpty()) {
            throw new IllegalArgumentException("catalogue " + where + ": versions break the contracts of earlier ones"
                    + " (a later version within a major must require no more and ensure no less; withdraw it, or"
                    + " make it a new major): " + String.join("; ", broken));
        }
        return read;
    }

    /**
     * {@code a} and {@code b} together, as a reader joins the answers of two catalogues (spec 05, section 32): every
     * capability with the versions of both, every outcome and schema. Where both hold the same address, {@code a}'s is
     * kept. The policy is {@code a}'s.
     */
    public static Catalogue join(Catalogue a, Catalogue b) {
        Map<String, Capability> caps = new LinkedHashMap<>(a.capabilities());
        b.capabilities().forEach((name, cb) -> {
            Capability ca = caps.get(name);
            if (ca == null) {
                caps.put(name, cb);
                return;
            }
            List<Version> versions = new ArrayList<>(ca.versions() == null ? List.of() : ca.versions());
            Set<Address> have = new LinkedHashSet<>();
            versions.forEach(v -> have.add(v.address()));
            if (cb.versions() != null) {
                cb.versions().stream().filter(v -> !have.contains(v.address())).forEach(versions::add);
            }
            caps.put(name, new Capability(ca.kind() != null ? ca.kind() : cb.kind(),
                    ca.description() != null ? ca.description() : cb.description(), versions,
                    joinBy(ca.specs(), cb.specs(), Spec::address)));
        });
        return new Catalogue(fromSpecs(caps), joinBy(a.outcomes(), b.outcomes(), Recipe::address),
                joinBy(a.schemas(), b.schemas(), Schema::address), a.acceptUndeclared(),
                joinBy(a.templates(), b.templates(), Template::address));
    }

    /** Each version with what its specification says, if there is one: its contract, and where that is in its life. */
    private static Map<String, Capability> fromSpecs(Map<String, Capability> caps) {
        Map<String, Capability> out = new LinkedHashMap<>();
        caps.forEach((name, c) -> {
            if (c.specs().isEmpty() || c.versions() == null) {
                out.put(name, c);
                return;
            }
            Map<Address, Spec> specs = new LinkedHashMap<>();
            c.specs().forEach(s -> specs.put(s.address(), s));
            out.put(name, new Capability(c.kind(), c.description(), c.versions().stream().map(v -> {
                Spec spec = specs.get(CatalogueLog.bare(v.address()));
                return spec == null ? v : v.from(spec);
            }).toList(), c.specs()));
        });
        return out;
    }

    private static <T> List<T> joinBy(List<T> a, List<T> b, java.util.function.Function<T, Address> key) {
        List<T> out = new ArrayList<>(a);
        Set<Address> have = new LinkedHashSet<>();
        a.forEach(x -> have.add(key.apply(x)));
        b.stream().filter(x -> have.add(key.apply(x))).forEach(out::add);
        return out;
    }

    /** The capabilities, tooling, outcomes and templates of {@code whole}, without its schemas (spec 05, sections 11 and 43). */
    public static Catalogue listingOf(Catalogue whole) {
        // Outcomes too, since pass 7: the governor proposes moving recipes as well as versions (section 43).
        return new Catalogue(whole.capabilities(), whole.outcomes(), List.of(), whole.acceptUndeclared(), whole.templates());
    }

    /**
     * This catalogue, for somebody who knows which specifications each running version has been shown to meet (spec 05,
     * section 54). A version built for a deprecated one counts as deprecated only if it meets no other.
     */
    public Catalogue knowing(Map<Address, Set<Address>> met) {
        Map<String, Capability> out = new LinkedHashMap<>();
        capabilities.forEach((name, c) -> out.put(name, c.versions() == null ? c : new Capability(c.kind(), c.description(),
                c.versions().stream().map(v -> best(c, v, met).isPresent() ? v.notDeprecated() : v).toList(), c.specs())));
        return new Catalogue(out, outcomes, schemas, acceptUndeclared, templates);
    }

    /**
     * The newest specification that {@code v} has been shown to meet, and that it may be used for. It is one of the same
     * major version, since that is all that a request for {@code v} may ask for.
     */
    private static Optional<Spec> best(Capability c, Version v, Map<Address, Set<Address>> met) {
        int major = v.address().version().orElseThrow().part(0);
        return c.specs().stream().filter(s -> met.getOrDefault(v.address(), Set.of()).contains(s.address()))
                .filter(s -> s.deprecated() == null && !s.isWithdrawn())
                .filter(s -> s.address().version().orElseThrow().part(0) == major)
                .max(java.util.Comparator.comparing(s -> s.address().version().orElseThrow()));
    }

    /**
     * The actions a plan can be made of, when it is known which specifications each running version has been shown to meet.
     * One that meets a newer specification than it was built for ensures what the newer one does, which is never less: a
     * version can't leave out what an earlier one of its major gives.
     */
    public List<Action> actions(Map<Address, Set<Address>> met) {
        List<Action> out = new ArrayList<>();
        knowing(met).capabilities().values().forEach(c -> {
            if (c.versions() != null) {
                c.versions().forEach(v -> v.action().map(a -> best(c, v, met)
                        .filter(s -> s.contract() != null && newer(s.address(), v.address()))
                        .map(s -> a.shownToKeep(s.contract())).orElse(a)).ifPresent(out::add));
            }
        });
        return out;
    }

    private static boolean newer(Address a, Address b) {
        return a.version().orElseThrow().isNewerThan(b.version().orElseThrow());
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
     * The template for {@code version} where it runs as {@code runs} (remote, local): the one its entry names, or else
     * the one for that. Fails, saying why, if there is none.
     */
    public Template template(Address version, String runs) {
        return template(version, runs, null);
    }

    /** The same for something made from a recipe of parts, which isn't a version here: {@code recipes} is what its recipe names. */
    public Template template(Address version, String runs, Address recipes) {
        Address named = recipes != null ? recipes : capabilities.values().stream()
                .flatMap(c -> c.versions() == null ? Stream.<Version>empty() : c.versions().stream())
                .filter(v -> v.address().equals(version)).map(Version::template).filter(java.util.Objects::nonNull)
                .findFirst().orElse(null);
        return templates.stream().filter(t -> named != null ? t.address().equals(named) : runs.equals(t.runs()))
                .findFirst().orElseThrow(() -> new IllegalArgumentException(named != null
                        ? version + " names " + named + ", which isn't a template in the catalogue"
                        : "the catalogue has no template for what runs " + runs + ", so nothing says how long " + version
                                + " may take"));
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
