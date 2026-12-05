package dev.amorphic.catalogue;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The catalogue's store: a log of changes, in order, never edited (spec 05, section 17). A change sets aspects of one
 * entry (the first change to an address adds it) or sets the policy. Changes are numbered from 1; the catalogue's
 * version is the number of the last one. Reading the log from the start gives the catalogue as of now ({@link #fold}).
 *
 * <p>The store is YAML: {@code changes:}, a list, each item either {@code entry: <address>} with the aspects it sets
 * and an optional {@code note}, or {@code policy: { accept-undeclared: ... }}. A schema's {@code content} aspect names
 * its file, relative to the store, and the text is read in when the log is read.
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

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory())
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);

    private final List<Change> changes;
    private final Path dir;
    private final String where;

    private CatalogueLog(List<Change> changes, Path dir, String where) {
        this.changes = List.copyOf(changes);
        this.dir = dir;
        this.where = where;
    }

    /** Reads the store. A store that isn't a log of changes fails here. */
    public static CatalogueLog read(Path store) {
        String text;
        try {
            text = Files.readString(store);
        } catch (java.nio.file.NoSuchFileException e) {
            throw new IllegalArgumentException("cannot read catalogue " + store + ": file not found", e);
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot read catalogue " + store + ": " + e.getMessage(), e);
        }
        return parse(text, store.toAbsolutePath().getParent(), store.toString());
    }

    /** The log in {@code text}, its schema files read from {@code dir}. {@code where} names it in errors. */
    public static CatalogueLog parse(String text, Path dir, String where) {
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
        return new CatalogueLog(changes, dir, where);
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
        Aspects.Sort sort;
        try {
            entry = Address.parse(o.get("entry").asText());
            sort = Aspects.Sort.of(entry);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(at + ": " + e.getMessage(), e);
        }
        Map<String, JsonNode> set = new LinkedHashMap<>();
        o.properties().forEach(p -> {
            String name = p.getKey();
            if (name.equals("entry") || name.equals("note")) {
                return;
            }
            if (!sort.aspects().contains(name)) {
                throw new IllegalArgumentException(at + " (" + entry + "): a " + sort.label() + " has no aspect '" + name
                        + "' (it may have " + String.join(", ", sort.aspects()) + ")");
            }
            JsonNode body = p.getValue();
            if (!body.isObject()) {
                throw new IllegalArgumentException(at + " (" + entry + "): aspect '" + name + "' is a mapping");
            }
            Set<String> fields = Aspects.FIELDS.get(name);
            if (fields != null) {
                body.fieldNames().forEachRemaining(f -> {
                    if (!fields.contains(f) || (name.equals(Aspects.CONTENT) && f.equals("content"))) {
                        throw new IllegalArgumentException(at + " (" + entry + "): aspect '" + name + "' has no field '"
                                + f + "'");
                    }
                });
            }
            if (name.equals(Aspects.ABOUT) && sort != Aspects.Sort.CAPABILITY && body.has("kind")) {
                throw new IllegalArgumentException(at + " (" + entry + "): only a capability has a kind");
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

    /** The number of the last change: the catalogue's version, as text. "0" for an empty log. */
    public String version() {
        return String.valueOf(changes.size());
    }

    /**
     * The catalogue as of now, read from the start. A change that breaks the log's rules fails here, naming it: an
     * entry's version before its capability, an aspect fixed once given set again differently, a schema file that
     * isn't there.
     */
    public CatalogueCopy fold(Address catalogue) {
        Map<Address, Entry> entries = new LinkedHashMap<>();
        Boolean acceptUndeclared = null;
        for (Change c : changes) {
            String at = "catalogue " + where + ", " + c;
            if (c.isPolicy()) {
                acceptUndeclared = c.acceptUndeclared();
                continue;
            }
            Entry was = entries.get(c.entry());
            if (was == null && c.entry().version().isPresent() && Aspects.Sort.of(c.entry()) == Aspects.Sort.VERSION
                    && !entries.containsKey(Address.of(c.entry().kind(), c.entry().name()))) {
                throw new IllegalArgumentException(at + ": add the capability " + Address.of(c.entry().kind(),
                        c.entry().name()) + " before its versions");
            }
            Map<String, Aspect> set = new LinkedHashMap<>();
            for (Map.Entry<String, JsonNode> s : c.set().entrySet()) {
                JsonNode body = s.getKey().equals(Aspects.CONTENT) ? content(c, s.getValue(), at) : s.getValue();
                Aspect a = new Aspect(Aspects.schema(s.getKey()), body);
                Aspect before = was == null ? null : was.aspects().get(s.getKey());
                if (before != null && Aspects.FIXED.contains(s.getKey()) && !before.body().equals(body)) {
                    throw new IllegalArgumentException(at + " changes the " + s.getKey() + " of " + c.entry()
                            + ", which is part of what it is and can't change once given: publish a new version instead");
                }
                set.put(s.getKey(), a);
            }
            entries.put(c.entry(), was == null ? new Entry(c.entry(), set) : was.with(set));
        }
        List<Entry> all = List.copyOf(entries.values());
        return new CatalogueCopy(catalogue, version(), all, acceptUndeclared,
                Entries.catalogue(all, acceptUndeclared, where));
    }

    private ObjectNode content(Change c, JsonNode body, String at) {
        if (!body.hasNonNull("file")) {
            throw new IllegalArgumentException(at + ": a schema's content names its file");
        }
        Path file = dir.resolve(body.get("file").asText()).normalize();
        ObjectNode filled = ((ObjectNode) body).deepCopy();
        try {
            filled.put("content", Files.readString(file));
        } catch (IOException e) {
            throw new IllegalArgumentException(at + ": schema " + c.entry() + " points to " + body.get("file").asText()
                    + ", which doesn't exist");
        }
        return filled;
    }

    /**
     * The addresses changed after change {@code position} (spec 05, section 19): each entry a later change sets (a
     * capability's change names each of its versions too) and the catalogue's own address if the policy was set.
     */
    public Set<Address> changedAfter(int position, CatalogueCopy now) {
        Set<Address> out = new LinkedHashSet<>();
        for (Change c : changes.subList(Math.min(position, changes.size()), changes.size())) {
            if (c.isPolicy()) {
                out.add(now.address());
            } else {
                out.add(c.entry());
                if (Aspects.Sort.of(c.entry()) == Aspects.Sort.CAPABILITY) {
                    now.entries().stream()
                            .filter(e -> e.sort() == Aspects.Sort.VERSION && e.address().kind().equals(c.entry().kind())
                                    && e.address().name().equals(c.entry().name()))
                            .forEach(e -> out.add(e.address()));
                }
            }
        }
        return out;
    }
}
