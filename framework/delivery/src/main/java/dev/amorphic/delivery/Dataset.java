package dev.amorphic.delivery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * A dataset as an inventory item: spec 01's {@code Instance} for data. {@code id} is its reference, given when it is
 * delivered ({@code pkg:dataset/loaves?id=2026-12-10.1}); {@code realises} is what it is ({@code pkg:schema/loaves@1.0});
 * {@code stored} is where its bytes are; {@code hash} is the check, the SHA-256 of its content, recorded once on
 * delivery and never changed. Two deliveries with the same content are still two items with two ids; equal hashes
 * mean equal content.
 */
public record Dataset(Address id, Address realises, String stored, String hash) {

    public Dataset {
        if (id == null || !"dataset".equals(id.kind()) || id.qualifier("id").isEmpty()) {
            throw new IllegalArgumentException("a dataset's id is pkg:dataset/<name>?id=<id>; got " + id);
        }
        if (hash == null || hash.isBlank()) {
            throw new IllegalArgumentException("a dataset carries the hash of its content");
        }
    }

    /** The id for the {@code n}th item named {@code name} delivered in {@code cycle}: {@code pkg:dataset/<name>?id=<cycle>.<n>}. */
    public static Address id(String name, String cycle, int n) {
        return Address.of("dataset", name).with("id", cycle + "." + n);
    }

    /** The SHA-256 of {@code content}, in hex. */
    public static String hash(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always there", e);
        }
    }

    public static String hash(String content) {
        return hash(content.getBytes(StandardCharsets.UTF_8));
    }

    /** Whether the two hold the same content: their hashes are equal. */
    public boolean sameContent(Dataset other) {
        return hash.equals(other.hash);
    }

    /** Whether {@code content} is still what was delivered. */
    public boolean holds(byte[] content) {
        return hash.equals(hash(content));
    }

    public ObjectNode json() {
        return JsonNodeFactory.instance.objectNode().put("id", id.toString())
                .put("realises", realises == null ? null : realises.toString()).put("stored", stored).put("hash", hash);
    }

    public static Dataset read(JsonNode n) {
        String realises = n.path("realises").asText(null);
        return new Dataset(Address.parse(n.path("id").asText()), realises == null ? null : Address.parse(realises),
                n.path("stored").asText(null), n.path("hash").asText(null));
    }
}
