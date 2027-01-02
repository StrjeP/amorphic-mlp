package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads entries (spec 05, section 16) as the typed {@link Catalogue} the rest of the system works with. A version's
 * aspects become the fields of a {@link Catalogue.Version}, an outcome's its {@link dev.amorphic.composer.Recipe}, and
 * so on. Entries may hold only some of their aspects (an answer to a lookup that asked for some): what can't be read
 * without the aspects left out (an outcome with no recipe, a schema with no content) is left out of the typed view.
 */
public final class Entries {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;

    private Entries() {}

    /** {@code entries} as a typed catalogue, with the policy given (or null). {@code where} names them in errors. */
    public static Catalogue catalogue(Collection<Entry> entries, Boolean acceptUndeclared, String where) {
        return Catalogue.fromTree(tree(entries, acceptUndeclared), where);
    }

    /** The typed catalogue's own tree shape, built from entries. */
    static ObjectNode tree(Collection<Entry> entries, Boolean acceptUndeclared) {
        ObjectNode tree = F.objectNode();
        if (acceptUndeclared != null) {
            tree.put("accept-undeclared", acceptUndeclared);
        }
        Map<String, ObjectNode> caps = new LinkedHashMap<>();
        ArrayNode outcomes = F.arrayNode();
        ArrayNode schemas = F.arrayNode();
        ArrayNode templates = F.arrayNode();
        for (Entry e : entries) {
            switch (e.kind()) {
                case CAPABILITY -> {
                    ObjectNode cap = capability(caps, e.address());
                    JsonNode about = body(e, Aspects.ABOUT);
                    if (about != null) {
                        copy(about, cap, "kind", "description");
                    }
                }
                case VERSION -> {
                    ObjectNode v = F.objectNode().put("address", e.address().toString());
                    flatten(e, Aspects.PLACEMENT, v);
                    nest(e, Aspects.ACCESS, v);
                    JsonNode otherWays = body(e, Aspects.OTHER_WAYS);
                    if (otherWays != null) {
                        v.set(Aspects.OTHER_WAYS, otherWays.path("ways").deepCopy());
                    }
                    nest(e, Aspects.CONTRACT, v);
                    nest(e, Aspects.COST, v);
                    nest(e, Aspects.FUSION, v);
                    nest(e, Aspects.VISIBILITY, v);
                    flatten(e, Aspects.LIFECYCLE, v);
                    JsonNode template = body(e, Aspects.TEMPLATE);
                    if (template != null) {
                        v.set("template", template.path("name"));
                    }
                    ((ArrayNode) capability(caps, Address.of(e.address().kind(), e.address().name())).get("versions"))
                            .add(v);
                }
                case SPEC -> {
                    ObjectNode s = F.objectNode().put("address", e.address().toString());
                    copy(body(e, Aspects.SPEC), s, "description");
                    nest(e, Aspects.CONTRACT, s);
                    nest(e, Aspects.CASES, s);
                    flatten(e, Aspects.LIFECYCLE, s);
                    capability(caps, Address.of(e.address().kind(), e.address().name())).withArray("specs").add(s);
                }
                case OUTCOME -> {
                    JsonNode recipe = body(e, Aspects.RECIPE);
                    if (recipe != null) {
                        ObjectNode o = F.objectNode().put("address", e.address().toString());
                        JsonNode about = body(e, Aspects.ABOUT);
                        if (about != null) {
                            copy(about, o, "description");
                        }
                        copy(recipe, o, "input", "steps", "result");
                        nest(e, Aspects.VISIBILITY, o);
                        JsonNode plan = body(e, Aspects.PLAN);
                        if (plan != null) {
                            o.put("plan", plan.path("address").asText());
                        }
                        JsonNode lifecycle = body(e, Aspects.LIFECYCLE);
                        if (lifecycle != null && lifecycle.hasNonNull("withdrawn")) {
                            o.put("withdrawn", lifecycle.path("withdrawn").asText());
                        }
                        outcomes.add(o);
                    }
                }
                case DEFINITION, CATALOGUE, LOCATION, DATASET, PLACE, RECIPE -> {
                    // Definitions and links are the catalogue's own; readers of the typed view don't need them. Places are
                    // read by Places, and recipes of parts by RecipesOfParts.
                }
                case TEMPLATE -> {
                    JsonNode starting = body(e, Aspects.STARTING);
                    JsonNode comingBack = body(e, Aspects.COMING_BACK);
                    if (starting != null && comingBack != null) {
                        ObjectNode t = F.objectNode().put("address", e.address().toString());
                        JsonNode about = body(e, Aspects.ABOUT);
                        if (about != null) {
                            copy(about, t, "description", "runs");
                        }
                        t.set("starting", starting.deepCopy());
                        t.set("coming-back", comingBack.deepCopy());
                        templates.add(t);
                    }
                }
                case SCHEMA -> {
                    JsonNode content = body(e, Aspects.CONTENT);
                    if (content != null && content.hasNonNull("content")) {
                        ObjectNode s = F.objectNode().put("address", e.address().toString());
                        copy(content, s, "file", "content");
                        schemas.add(s);
                    }
                }
            }
        }
        ObjectNode capsNode = tree.putObject("capabilities");
        caps.forEach((name, cap) -> {
            // Versions last, so a capability reads as kind, description, versions.
            JsonNode versions = cap.remove("versions");
            cap.set("versions", versions);
            capsNode.set(name, cap);
        });
        tree.set("outcomes", outcomes);
        tree.set("schemas", schemas);
        tree.set("templates", templates);
        return tree;
    }

    private static ObjectNode capability(Map<String, ObjectNode> caps, Address address) {
        return caps.computeIfAbsent(address.name(), n -> {
            ObjectNode cap = F.objectNode();
            cap.putArray("versions");
            return cap;
        });
    }

    private static JsonNode body(Entry e, String aspect) {
        Aspect a = e.aspects().get(aspect);
        return a == null ? null : a.body();
    }

    private static void flatten(Entry e, String aspect, ObjectNode into) {
        JsonNode body = body(e, aspect);
        if (body != null) {
            body.properties().forEach(p -> into.set(p.getKey(), p.getValue().deepCopy()));
        }
    }

    private static void nest(Entry e, String aspect, ObjectNode into) {
        JsonNode body = body(e, aspect);
        if (body != null) {
            into.set(aspect, body.deepCopy());
        }
    }

    private static void copy(JsonNode from, ObjectNode into, String... fields) {
        for (String f : fields) {
            if (from.has(f)) {
                into.set(f, from.get(f).deepCopy());
            }
        }
    }
}
