package dev.amorphic.catalogue;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import dev.amorphic.addressing.Address;
import dev.amorphic.composer.Recipe;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The catalogue's store: a log of changes, in order, never edited (spec 05, section 17). A change sets aspects of one
 * entry (the first change to an address adds it) or sets the policy. Changes are numbered from 1; the catalogue's
 * change number is the number of the last one. Reading the log from the start gives the catalogue as of now ({@link #fold}).
 *
 * <p>The store is YAML: {@code changes:}, a list, each item either {@code entry: <address>} with the aspects it sets
 * and an optional {@code note}, or {@code policy: { accept-undeclared: ... }}. A schema's {@code content} aspect names
 * its file, relative to the store, and the text is read in when the log is read.
 *
 * <p>Every change is checked against the catalogue's definition as of that point in the log (pass 4, sections 23 to 25):
 * the kind's definition must name each aspect set, each body must satisfy its aspect's schema, and an aspect the definition marks
 * fixed can't be set again differently. The log starts from the {@link #ROOT root}, built in.
 */
public final class CatalogueLog {

    /**
     * One change. {@code entry} and {@code set} for a change to an entry, or {@code acceptUndeclared} for a change to
     * the policy. {@code raw} is the change as written, which never changes once it is in the log.
     */
    public record Change(int position, Address entry, Map<String, JsonNode> set, Boolean acceptUndeclared,
            String note, JsonNode raw) {

        public boolean isPolicy() {
            return entry == null;
        }

        @Override
        public String toString() {
            return "change " + position + (isPolicy() ? " (policy)" : " (" + entry + ")");
        }
    }

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory())
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);

    /** Reads a file a schema's content names. */
    interface Files {
        String read(String file) throws IOException;
    }

    private static final JsonSchemaFactory SCHEMAS = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
    private static final Map<String, JsonSchema> COMPILED = new ConcurrentHashMap<>();

    private final List<Change> changes;
    private final Files files;
    private final String where;

    private CatalogueLog(List<Change> changes, Files files, String where) {
        this.changes = List.copyOf(changes);
        this.files = files;
        this.where = where;
    }

    /** The catalogue's root (spec 05, section 24): the aspect schemas and the definitions at 1.0, before any log. */
    public static final Map<Address, Entry> ROOT;

    static {
        CatalogueLog root = rootLog();
        Folding f = new Folding(Map.of(), root.where);
        root.changes.forEach(c -> f.apply(c, root.files, false));
        ROOT = java.util.Collections.unmodifiableMap(f.entries);
    }

    /** The root's own log, read from the jar. */
    static CatalogueLog rootLog() {
        Files fromJar = file -> {
            try (InputStream in = CatalogueLog.class.getResourceAsStream("root/" + file)) {
                if (in == null) {
                    throw new java.nio.file.NoSuchFileException("root/" + file);
                }
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        };
        try {
            return parse(fromJar.read("root.yaml"), fromJar, "the catalogue's root");
        } catch (IOException e) {
            throw new IllegalStateException("the catalogue's root is missing from the jar", e);
        }
    }

    /** Reads the root's log again, checking every change against the root itself: it must describe itself. */
    static void checkRoot() {
        CatalogueLog root = rootLog();
        Folding f = new Folding(ROOT, root.where);
        root.changes.forEach(c -> f.apply(c, root.files, true));
    }

    /** Reads the store. A store that isn't a log of changes fails here. */
    public static CatalogueLog read(Path store) {
        String text;
        try {
            text = java.nio.file.Files.readString(store);
        } catch (java.nio.file.NoSuchFileException e) {
            throw new IllegalArgumentException("cannot read catalogue " + store + ": file not found", e);
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot read catalogue " + store + ": " + e.getMessage(), e);
        }
        Path dir = store.toAbsolutePath().getParent();
        return parse(text, file -> java.nio.file.Files.readString(dir.resolve(file).normalize()), store.toString());
    }

    /** The log in {@code text}, its schema files read from {@code dir}. {@code where} names it in errors. */
    public static CatalogueLog parse(String text, Path dir, String where) {
        return parse(text, file -> java.nio.file.Files.readString(dir.resolve(file).normalize()), where);
    }

    static CatalogueLog parse(String text, Files files, String where) {
        JsonNode read;
        try {
            read = YAML.readTree(text);
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot read catalogue " + where + ": " + e.getMessage(), e);
        }
        if (!(read instanceof ObjectNode tree) || !tree.has("changes")) {
            throw new IllegalArgumentException("catalogue " + where + " is not a log: it needs 'changes', a list");
        }
        tree.fieldNames().forEachRemaining(f -> {
            if (!f.equals("changes")) {
                throw new IllegalArgumentException("catalogue " + where + " has '" + f + "'; a catalogue is only its"
                        + " 'changes'");
            }
        });
        if (!tree.get("changes").isArray()) {
            throw new IllegalArgumentException("catalogue " + where + ": 'changes' is a list");
        }
        List<Change> changes = new ArrayList<>();
        int position = 0;
        for (JsonNode raw : tree.get("changes")) {
            changes.add(change(++position, raw, where));
        }
        return new CatalogueLog(changes, files, where);
    }

    private static Change change(int position, JsonNode raw, String where) {
        String at = "catalogue " + where + ", change " + position;
        if (!(raw instanceof ObjectNode o)) {
            throw new IllegalArgumentException(at + " is not a mapping");
        }
        String note = o.hasNonNull("note") ? o.get("note").asText() : null;
        if (o.has("policy")) {
            JsonNode p = o.get("policy");
            o.fieldNames().forEachRemaining(f -> {
                if (!f.equals("policy") && !f.equals("note")) {
                    throw new IllegalArgumentException(at + " sets the policy, so it has nothing else but a note; got '"
                            + f + "'");
                }
            });
            if (!p.isObject() || !p.has("accept-undeclared") || p.size() != 1 || !p.get("accept-undeclared").isBoolean()) {
                throw new IllegalArgumentException(at + ": the policy is { accept-undeclared: true|false }");
            }
            return new Change(position, null, Map.of(), p.get("accept-undeclared").asBoolean(), note, raw);
        }
        if (!o.hasNonNull("entry")) {
            throw new IllegalArgumentException(at + " names neither an entry nor the policy");
        }
        Address entry;
        Aspects.Kind kind;
        try {
            entry = Address.parse(o.get("entry").asText());
            kind = Aspects.Kind.of(entry);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(at + ": " + e.getMessage(), e);
        }
        Map<String, JsonNode> set = new LinkedHashMap<>();
        o.properties().forEach(p -> {
            String name = p.getKey();
            if (name.equals("entry") || name.equals("note")) {
                return;
            }
            Aspects.check(Set.of(name));
            JsonNode body = p.getValue();
            if (!body.isObject()) {
                throw new IllegalArgumentException(at + " (" + entry + "): aspect '" + name + "' is a mapping");
            }
            if (kind == Aspects.Kind.SCHEMA && name.equals(Aspects.CONTENT) && body.has("content")) {
                throw new IllegalArgumentException(at + " (" + entry + "): a schema's content names its file; its text"
                        + " is read in from there");
            }
            set.put(name, body);
        });
        if (set.isEmpty()) {
            throw new IllegalArgumentException(at + " (" + entry + ") sets no aspects");
        }
        return new Change(position, entry, set, null, note, raw);
    }

    public List<Change> changes() {
        return changes;
    }

    /** The number of the last change: the catalogue's change number, as text. "0" for an empty log. */
    public String changeNumber() {
        return String.valueOf(changes.size());
    }

    /**
     * The catalogue as of now: the root, then the log read from the start. A change that breaks the log's rules fails
     * here, naming it: an aspect its kind's definition doesn't name, a body its schema refuses, a fixed aspect set again
     * differently, an entry's version before its capability, a schema file that isn't there, a definition that drops an
     * aspect.
     */
    public CatalogueCopy fold(Address catalogue) {
        Folding f = new Folding(ROOT, where);
        changes.forEach(c -> f.apply(c, files, true));
        List<Entry> all = List.copyOf(f.entries.values());
        all.stream().filter(e -> e.kind() == Aspects.Kind.VERSION && e.aspects().containsKey(Aspects.OTHER_WAYS)
                && !e.aspects().containsKey(Aspects.ACCESS)).findFirst().ifPresent(e -> {
                    throw new IllegalArgumentException("catalogue " + where + ": " + e.address() + " has "
                            + Aspects.OTHER_WAYS + " to call it, but no " + Aspects.ACCESS + " saying the usual one");
                });
        all.stream().filter(e -> e.kind() == Aspects.Kind.SPEC).forEach(e -> checkUse(e, f.entries));
        Places places = Places.of(all);
        places.specified().stream().map(Entry::address).filter(p -> places.reach(p).contains(p)).findFirst().ifPresent(p -> {
            throw new IllegalArgumentException("catalogue " + where + ": a place can't be inside itself, but " + p + " is");
        });
        Catalogue read = Entries.catalogue(all, f.acceptUndeclared, where);
        List<Address> loop = Recipe.loop(read.outcomes());
        if (!loop.isEmpty()) {
            throw new IllegalArgumentException("catalogue " + where + ": a recipe can't need itself, but "
                    + Recipe.inWords(loop));
        }
        return new CatalogueCopy(catalogue, changeNumber(), all, f.acceptUndeclared, read);
    }

    /** Whoever is told that a specification is deprecated is told what to use, so that has to be one, and another one. */
    private void checkUse(Entry spec, Map<Address, Entry> entries) {
        Aspect lifecycle = spec.aspects().get(Aspects.LIFECYCLE);
        if (lifecycle == null || !lifecycle.body().has("deprecated")) {
            return;
        }
        Address use = Address.parse(lifecycle.body().path("deprecated").path("use").asText());
        Entry instead = entries.get(use);
        if (use.equals(spec.address()) || instead == null || instead.kind() != Aspects.Kind.SPEC
                || !use.kind().equals(spec.address().kind()) || !use.name().equals(spec.address().name())) {
            throw new IllegalArgumentException("catalogue " + where + ": " + spec.address() + " is deprecated, and says to use "
                    + use + ", which isn't another specification of the same thing here");
        }
    }

    /** The entries as changes are applied, with the definition in force for each kind. */
    private static final class Folding {
        final Map<Address, Entry> entries;
        final Map<Aspects.Kind, Definition> definitions = new java.util.EnumMap<>(Aspects.Kind.class);
        final Map<String, PlaceKind> placeKinds = new LinkedHashMap<>();
        final String where;
        Boolean acceptUndeclared;

        Folding(Map<Address, Entry> start, String where) {
            this.entries = new LinkedHashMap<>(start);
            this.where = where;
            start.values().stream().filter(e -> e.kind() == Aspects.Kind.DEFINITION).forEach(e -> {
                if (PlaceKind.isFor(e.address())) {
                    Places.use(PlaceKind.of(e), placeKinds);
                } else {
                    use(Definition.of(e));
                }
            });
        }

        private void use(Definition m) {
            Definition now = definitions.get(m.kind());
            if (now == null || m.address().version().orElseThrow().isNewerThan(now.address().version().orElseThrow())) {
                definitions.put(m.kind(), m);
            }
        }

        void apply(Change c, Files files, boolean checked) {
            String at = "catalogue " + where + ", " + c;
            if (c.isPolicy()) {
                acceptUndeclared = c.acceptUndeclared();
                return;
            }
            Entry was = entries.get(c.entry());
            Aspects.Kind kind = was != null ? was.kind() : Aspects.Kind.of(c.entry(), c.set().keySet());
            if (checked && c.set().containsKey(Aspects.SPEC)) {
                checkSpec(c.entry(), kind, at);
            }
            if (was == null && (kind == Aspects.Kind.VERSION || kind == Aspects.Kind.SPEC)
                    && !entries.containsKey(Address.of(c.entry().kind(), c.entry().name()))) {
                throw new IllegalArgumentException(at + ": add the capability " + Address.of(c.entry().kind(),
                        c.entry().name()) + " before its versions");
            }
            Definition definition = definitions.get(kind);
            if (checked && definition == null) {
                throw new IllegalArgumentException(at + ": there is no definition for a " + kind.label());
            }
            Map<String, Aspect> set = new LinkedHashMap<>();
            for (Map.Entry<String, JsonNode> s : c.set().entrySet()) {
                String name = s.getKey();
                JsonNode body = s.getValue();
                if (kind == Aspects.Kind.SCHEMA && name.equals(Aspects.CONTENT)) {
                    body = content(c, body, files, at);
                } else if (kind == Aspects.Kind.SPEC && name.equals(Aspects.CASES)) {
                    body = cases(body, files, at);
                }
                Definition.Part part = definition == null ? null : definition.aspects().get(name);
                if (checked) {
                    if (part == null) {
                        throw new IllegalArgumentException(at + ": a " + kind.label() + " has no aspect '" + name
                                + "' (its definition, " + definition.address() + ", names " + String.join(", ",
                                        definition.aspects().keySet()) + ")");
                    }
                    List<String> faults = validate(schemaText(part.schema(), at), body);
                    if (!faults.isEmpty()) {
                        throw new IllegalArgumentException(at + ": its " + name + " doesn't follow "
                                + part.schema() + ": " + String.join("; ", faults));
                    }
                    Aspect before = was == null ? null : was.aspects().get(name);
                    if (before != null && part.fixed() && !before.body().equals(body)) {
                        throw new IllegalArgumentException(at + " changes the " + name + " of " + c.entry()
                                + ", which is part of what it is and can't change once given: publish a new version"
                                + " instead");
                    }
                }
                set.put(name, new Aspect(part != null ? part.schema() : schemaOfRoot(kind, name), body));
            }
            Entry next = was == null ? new Entry(c.entry(), set) : was.with(set);
            if (kind == Aspects.Kind.PLACE && checked) {
                checkPlace(next, at);
            }
            if (kind == Aspects.Kind.RECIPE && checked) {
                try {
                    RecipesOfParts.of(entries.values()).check(next, was == null);
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(at + ": " + e.getMessage(), e);
                }
            }
            if (kind == Aspects.Kind.DEFINITION && PlaceKind.isFor(c.entry())) {
                PlaceKind place;
                try {
                    place = PlaceKind.of(next);
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(at + ": " + e.getMessage(), e);
                }
                if (checked) {
                    checkPlaceKind(place, at);
                }
                entries.put(c.entry(), next);
                Places.use(place, placeKinds);
            } else if (kind == Aspects.Kind.DEFINITION) {
                Definition m;
                try {
                    m = Definition.of(next);
                } catch (RuntimeException e) {
                    throw new IllegalArgumentException(at + ": " + e.getMessage(), e);
                }
                if (checked) {
                    checkDefinition(m, at);
                }
                entries.put(c.entry(), next);
                use(m);
            } else {
                entries.put(c.entry(), next);
            }
        }

        /** A specification is for whoever builds the version, and an entry is one from its first change or not at all. */
        private static void checkSpec(Address entry, Aspects.Kind kind, String at) {
            if (kind == Aspects.Kind.VERSION) {
                throw new IllegalArgumentException(at + ": " + entry + " is already here as something that runs, so it"
                        + " can't become the specification of its version");
            }
            if (kind == Aspects.Kind.SPEC && !entry.qualifiers().isEmpty()) {
                throw new IllegalArgumentException(at + ": a specification is for every build of a version, so its address"
                        + " is " + bare(entry) + ", with nothing after the version; got " + entry);
            }
        }

        /** A place's address says what its kind needs and no more, and so does each place it says it is inside. */
        private void checkPlace(Entry place, String at) {
            Places known = new Places(placeKinds, Map.of());
            try {
                known.check(place.address());
                Places.said(place).forEach(known::check);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(at + ": " + e.getMessage(), e);
            }
        }

        /**
         * What a kind of place is inside has to be described first, and an address has to name all of it: a cluster is
         * known by its region, so whatever is known by its cluster is known by that region too. Within a major, what
         * identifies one never changes, or addresses already written would stop meaning what they did.
         */
        private void checkPlaceKind(PlaceKind place, String at) {
            PlaceKind now = placeKinds.get(place.kind());
            if (now != null && (now.definition().version().orElseThrow().part(0)
                    != place.definition().version().orElseThrow().part(0) || !now.inside().equals(place.inside()))) {
                throw new IllegalArgumentException(at + ": a " + place.kind() + " is already known by "
                        + (now.inside().isEmpty() ? "its name alone" : now.inside()) + " (" + now.definition()
                        + "), and changing that would change what addresses mean");
            }
            place.inside().forEach((qualifier, kind) -> {
                PlaceKind outer = placeKinds.get(kind);
                if (outer == null) {
                    throw new IllegalArgumentException(at + ": a " + place.kind() + " is inside a " + kind
                            + ", which has no definition yet");
                }
                outer.inside().forEach((needs, of) -> {
                    if (!of.equals(place.inside().get(needs))) {
                        throw new IllegalArgumentException(at + ": a " + kind + " is known by its " + needs + " (" + of
                                + "), so a " + place.kind() + ", which is inside one, has to be as well");
                    }
                });
            });
        }

        /** A new definition keeps every aspect of the earlier versions in its major, and names schemas the catalogue has. */
        private void checkDefinition(Definition m, String at) {
            Definition now = definitions.get(m.kind());
            if (now != null && m.major() != now.major()) {
                throw new IllegalArgumentException(at + ": " + m.address() + " is a new major of the " + m.kind().label()
                        + " definition; reading entries written under one major as another needs lenses, which aren't"
                        + " built yet");
            }
            for (Entry e : entries.values()) {
                if (e.kind() != Aspects.Kind.DEFINITION || e.address().equals(m.address())
                        || !e.address().name().equals(m.address().name())) {
                    continue;
                }
                Definition earlier = Definition.of(e);
                if (earlier.major() != m.major()
                        || !m.address().version().orElseThrow().isNewerThan(earlier.address().version().orElseThrow())) {
                    continue;
                }
                earlier.aspects().forEach((name, part) -> {
                    if (!part.equals(m.aspects().get(name))) {
                        throw new IllegalArgumentException(at + ": " + m.address() + " drops or changes the aspect '"
                                + name + "' of " + earlier.address() + " (a later definition in a major keeps every aspect,"
                                + " with the same schema; it may add aspects)");
                    }
                });
            }
            m.aspects().forEach((name, part) -> schemaText(part.schema(), at + " (aspect '" + name + "')"));
        }

        private String schemaText(Address schema, String at) {
            Entry s = entries.get(schema);
            Aspect content = s == null ? null : s.aspects().get(Aspects.CONTENT);
            if (content == null || !content.body().hasNonNull("content")) {
                throw new IllegalArgumentException(at + ": schema " + schema + " is not in the catalogue (add it before"
                        + " a definition names it)");
            }
            return content.body().get("content").asText();
        }

        /** Only while the root itself is read: the schema the root gives an aspect, from its own definitions. */
        private Address schemaOfRoot(Aspects.Kind kind, String name) {
            Definition m = definitions.get(kind);
            if (m != null && m.aspects().containsKey(name)) {
                return m.aspects().get(name).schema();
            }
            return Address.parse("pkg:schema/catalogue-" + (name.equals(Aspects.ABOUT) ? kind.label() + "-" : "")
                    + name + "@1.0");
        }
    }

    /** The address of a version's specification: the version's own, with nothing that says what it is made with. */
    public static Address bare(Address version) {
        return version.qualifiers().isEmpty() ? version : version.broaden().orElseThrow();
    }

    /** What {@code body} breaks of the JSON Schema {@code schema}, or nothing. */
    static List<String> validate(String schema, JsonNode body) {
        JsonSchema s = COMPILED.computeIfAbsent(schema, SCHEMAS::getSchema);
        return s.validate(body).stream().map(ValidationMessage::getMessage).sorted().toList();
    }

    private static ObjectNode content(Change c, JsonNode body, Files files, String at) {
        if (!body.hasNonNull("file")) {
            throw new IllegalArgumentException(at + ": a schema's content names its file");
        }
        ObjectNode filled = ((ObjectNode) body).deepCopy();
        try {
            filled.put("content", files.read(body.get("file").asText()));
        } catch (IOException e) {
            throw new IllegalArgumentException(at + ": schema " + c.entry() + " points to " + body.get("file").asText()
                    + ", which doesn't exist");
        }
        return filled;
    }

    /** A specification's test cases, which are either written in the log or in a file that it names. */
    private static JsonNode cases(JsonNode body, Files files, String at) {
        if (!body.hasNonNull("file")) {
            return body;
        }
        String file = body.get("file").asText();
        try {
            return JSON.readTree(files.read(file));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalArgumentException(at + ": its cases are in " + file + ", which isn't JSON: "
                    + e.getOriginalMessage(), e);
        } catch (IOException e) {
            throw new IllegalArgumentException(at + ": its cases are in " + file + ", which doesn't exist", e);
        }
    }

    /**
     * The addresses changed after change {@code position} (spec 05, section 19): each entry a later change sets (a
     * capability's change names each of its versions too, and a specification's each build of its version) and the
     * catalogue's own address if the policy was set.
     */
    public Set<Address> changedAfter(int position, CatalogueCopy now) {
        Set<Address> out = new LinkedHashSet<>();
        for (Change c : changes.subList(Math.min(position, changes.size()), changes.size())) {
            if (c.isPolicy()) {
                out.add(now.address());
            } else {
                out.add(c.entry());
                if (Aspects.Kind.of(c.entry()) == Aspects.Kind.CAPABILITY) {
                    now.entries().stream()
                            .filter(e -> e.kind() == Aspects.Kind.VERSION && e.address().kind().equals(c.entry().kind())
                                    && e.address().name().equals(c.entry().name()))
                            .forEach(e -> out.add(e.address()));
                } else if (now.entries().stream().anyMatch(e -> e.kind() == Aspects.Kind.SPEC
                        && e.address().equals(c.entry()))) {
                    now.entries().stream().filter(e -> e.kind() == Aspects.Kind.VERSION
                            && bare(e.address()).equals(c.entry())).forEach(e -> out.add(e.address()));
                }
            }
        }
        return out;
    }
}
