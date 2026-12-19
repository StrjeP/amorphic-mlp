package dev.amorphic.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * New versions of different steps that are judged as one change, as {@code together.yaml} has them.
 *
 * @param versions in the order their steps run
 * @param note     why they belong together
 */
public record Together(List<Address> versions, String note) {

    public Together {
        versions = List.copyOf(versions);
        if (versions.size() < 2 || versions.stream().map(v -> v.kind() + "/" + v.name()).distinct().count() < versions.size()) {
            throw new IllegalArgumentException("versions judged together must be of two steps or more, one of each: " + versions);
        }
    }

    static List<Together> read(Path file) {
        try {
            List<Together> out = new ArrayList<>();
            for (JsonNode t : new ObjectMapper(new YAMLFactory()).readTree(file.toFile()).path("together")) {
                List<Address> versions = new ArrayList<>();
                t.path("versions").forEach(v -> versions.add(Address.parse(v.asText())));
                out.add(new Together(versions, t.path("note").asText()));
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Names them in a proposal's id: {@code policy-1.2-and-draft-1.2}. */
    String id() {
        return versions.stream().map(v -> v.name() + "-" + v.version().orElseThrow()).collect(Collectors.joining("-and-"));
    }

    /** Names them in a sentence: {@code policy@1.2 and draft@1.2}. */
    String words() {
        return versions.stream().map(v -> v.name() + "@" + v.version().orElseThrow()).collect(Collectors.joining(" and "));
    }
}
