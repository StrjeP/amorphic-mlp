package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The catalogue, or a part of it, as of one point in time (spec 05): its content, read as a {@link Catalogue}, and
 * the catalogue's version, a hash of the whole content. The same content always has the same version. The catalogue
 * holds its whole content as a copy and answers lookups from it; the listing (section 11) is a copy of part of it,
 * at the whole catalogue's version.
 *
 * @param address the catalogue that served it
 * @param tree    the content as served (the wire form's {@code catalogue}), or null for one made in memory
 */
public record CatalogueCopy(Address address, String version, JsonNode tree, Catalogue catalogue) implements Lookups {

    /** The copy of {@code tree}, with its version worked out. A tree that isn't a catalogue fails here. */
    public static CatalogueCopy of(Address address, JsonNode tree) {
        return new CatalogueCopy(address, versionOf(tree), tree, Catalogue.fromTree(tree, address.toString()));
    }

    @Override
    public Answer lookup(Lookup lookup) {
        return Answer.of(address, version, catalogue, tree, lookup);
    }

    /** The capabilities and tooling, without outcomes and schemas, at this copy's version. */
    @Override
    public CatalogueCopy listing() {
        ObjectNode t = null;
        if (tree != null) {
            t = (ObjectNode) tree.deepCopy();
            t.remove("outcomes");
            t.remove("schemas");
        }
        return new CatalogueCopy(address, version, t, Catalogue.listingOf(catalogue));
    }

    @Override
    public Policy policy() {
        return new Policy(address, version, catalogue.acceptsUndeclared());
    }

    /**
     * The addresses whose entries this copy adds or alters since {@code before} (spec 05, section 13): a version (a
     * change to its capability's kind or description counts against each of its versions), an outcome or a schema,
     * and the catalogue's own address when its policy changed.
     */
    public Set<Address> changedSince(CatalogueCopy before) {
        Map<Address, JsonNode> was = entries(before.tree());
        Set<Address> changed = new LinkedHashSet<>();
        entries(tree).forEach((a, node) -> {
            if (!node.equals(was.get(a))) {
                changed.add(a);
            }
        });
        if (!Objects.equals(tree.get("accept-undeclared"), before.tree().get("accept-undeclared"))) {
            changed.add(address);
        }
        return changed;
    }

    private static Map<Address, JsonNode> entries(JsonNode tree) {
        Map<Address, JsonNode> out = new LinkedHashMap<>();
        tree.path("capabilities").properties().forEach(cap -> {
            ObjectNode about = ((ObjectNode) cap.getValue()).deepCopy();
            about.remove("versions");
            for (JsonNode v : cap.getValue().path("versions")) {
                ObjectNode entry = JsonNodeFactory.instance.objectNode();
                entry.set("capability", about);
                entry.set("version", v);
                out.put(Address.parse(v.path("address").asText()), entry);
            }
        });
        for (String section : new String[] {"outcomes", "schemas"}) {
            for (JsonNode n : tree.path(section)) {
                out.put(Address.parse(n.path("address").asText()), n);
            }
        }
        return out;
    }

    /** {@code sha256:} and the hash of the content's JSON text. */
    public static String versionOf(JsonNode tree) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(tree.toString().getBytes(StandardCharsets.UTF_8));
            return "sha256:" + HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The version, shortened for people: {@code sha256:3f9a1c2b}. */
    public String shortVersion() {
        return shorten(version);
    }

    public static String shorten(String version) {
        return version == null || version.length() <= 15 ? version : version.substring(0, 15);
    }
}
