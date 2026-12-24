package dev.amorphic.docker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.lens.Evidence;
import dev.amorphic.lens.Item;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What shows that the two lenses can be trusted, for whoever is asked to agree to them. It is worked out from answers that
 * were recorded from Docker, so that it comes to the same on every computer, and before Docker has been asked anything.
 */
final class Proof {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant RECORDED = Instant.parse("2026-12-24T17:10:15Z");
    private static final LocalDate ON = LocalDate.parse("2026-12-24");

    private Proof() {}

    /** Three containers on two networks: {@code oven}, {@code till}, and {@code mixer}, which has stopped. */
    static Docker.Answers recorded() {
        return new Docker.Answers(read("computer"), all("networks"), all("containers"), all("images"), all("uses"));
    }

    static Evidence computer() {
        Docker.Answers said = recorded();
        Address address = Address.parse("pkg:place.computer/recorded");
        Item item = new Item(address, "nobody", Reader.aspects("computer", Sorted.computer(said.computer(), said.networks()), RECORDED));
        return new Evidence(ON, List.of(new Evidence.Example(item, expected("computer", """
                { "identity": "00000000-1111-2222-3333-444444444444", "memory": 5229051904, "processors": 4,
                  "networks": ["bridge", "host", "kitchen", "none", "shop"] }"""))),
                List.of(pair(item, "computer.rest", "{ \"HttpProxy\": \"http://cook:another-password@proxy\" }")));
    }

    static Evidence container() {
        Item oven = item("oven");
        return new Evidence(ON, List.of(
                new Evidence.Example(oven, expected("container", """
                        { "name": "oven", "instance": "pkg:instance/oven", "running": true, "networks": ["kitchen"],
                          "id": "73263b4ff34f1e0d6f0a23ea2bfea51c62cd83036d93a190a2ca1a9767298fc1",
                          "image": "sha256:25e8954c55b82fc965901d929b3b1c3e7b4620222ee68f283ccfbef4e53ee1df",
                          "image-named": "kitchen/oven:1.0", "memory-allowed": 268435456, "processors-allowed": 500000000,
                          "memory-used": "476KiB / 256MiB" }""")),
                // One with no label, and no limit. That it has no label has to be said.
                new Evidence.Example(item("till"), expected("container", """
                        { "name": "till", "instance": null, "networks": ["kitchen", "shop"], "memory-allowed": 0 }""")),
                // One that has stopped, so it isn't using anything.
                new Evidence.Example(item("mixer"), expected("container", """
                        { "name": "mixer", "running": false, "memory-used": null, "processors-used": null }"""))),
                List.of(pair(oven, "container.settings", "[\"PASSWORD=another-password\"]"),
                        pair(oven, "container.command", "{ \"args\": [\"--password=another-password\"] }"),
                        pair(oven, "container.labels", "{ \"note\": \"another-password\" }"),
                        pair(oven, "container.files", "{ \"mounts\": [\"/home/somebody-else\"] }"),
                        pair(oven, "container.rest", "{ \"something-new\": \"another-password\" }")));
    }

    private static Item item(String name) {
        Docker.Answers said = recorded();
        JsonNode one = said.containers().stream().filter(c -> c.path("Name").asText().equals("/" + name)).findFirst().orElseThrow();
        return Reader.container(one, said, Reader.containersOf("recorded"), RECORDED);
    }

    private static Map<String, JsonNode> expected(String aspect, String json) {
        Map<String, JsonNode> all = new LinkedHashMap<>();
        // Read as they would be from Docker, so that a number is the same kind of number.
        parse(json).properties().forEach(f -> all.put(aspect + "." + f.getKey(), f.getValue().isNull() ? null : f.getValue()));
        return all;
    }

    private static Evidence.Pair pair(Item item, String place, String instead) {
        return new Evidence.Pair(item, place, parse(instead));
    }

    private static JsonNode parse(String json) {
        try {
            return JSON.readTree(json);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<JsonNode> all(String name) {
        List<JsonNode> all = new ArrayList<>();
        read(name).forEach(all::add);
        return all;
    }

    private static JsonNode read(String name) {
        try (InputStream in = Proof.class.getResourceAsStream("recorded/" + name + ".json")) {
            return JSON.readTree(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
