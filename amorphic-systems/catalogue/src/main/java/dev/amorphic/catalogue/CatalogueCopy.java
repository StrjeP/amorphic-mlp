package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * The catalogue as of one point in time (spec 05): its content, read as a {@link Catalogue}, and its version, a
 * hash of the content. The same content always has the same version.
 *
 * @param address the catalogue that served it
 * @param tree    the content as served (the wire form's {@code catalogue})
 */
public record CatalogueCopy(Address address, String version, JsonNode tree, Catalogue catalogue) {

    /** The copy of {@code tree}, with its version worked out. A tree that isn't a catalogue fails here. */
    public static CatalogueCopy of(Address address, JsonNode tree) {
        return new CatalogueCopy(address, versionOf(tree), tree, Catalogue.fromTree(tree, address.toString()));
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
