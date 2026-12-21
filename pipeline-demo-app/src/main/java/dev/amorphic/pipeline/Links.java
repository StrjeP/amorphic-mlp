package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.expectation.Asked;
import dev.amorphic.expectation.Rests;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** What each outcome says it rests on (act 3, slice 1), by the published catalogue. */
final class Links {

    private final FileCatalogue published;
    private final Path env;

    Links(FileCatalogue published, Path env) {
        this.published = published;
        this.env = env;
    }

    /** The outcomes that rest on others, by name, in the order they were published. */
    Map<String, Rests> all() {
        Map<String, Rests> out = new LinkedHashMap<>();
        for (Entry e : published.current().entries()) {
            if (e.address().kind().equals("outcome")) {
                says(e).ifPresent(r -> out.put(e.address().name(), r));
            }
        }
        return out;
    }

    /**
     * What {@code name} rests on, or if it doesn't say, what an outcome asked of somebody for it does: something
     * expected of us that somebody else works for rests on what they are sent.
     */
    Optional<Rests> of(String name) {
        List<Entry> outcomes = published.current().entries().stream().filter(e -> e.address().kind().equals("outcome")).toList();
        return outcomes.stream().filter(e -> e.address().name().equals(name)).flatMap(e -> says(e).stream())
                .reduce((a, b) -> b) // the latest version that says
                .or(() -> outcomes.stream().filter(e -> e.aspects().containsKey("asked"))
                        .filter(e -> Optional.ofNullable(Asked.read(e.aspects().get("asked").body()).serves())
                                .filter(s -> s.name().equals(name)).isPresent())
                        .flatMap(e -> says(e).stream()).findFirst());
    }

    private Optional<Rests> says(Entry e) {
        return (e.aspects().containsKey("rests") ? Optional.of(e.aspects().get("rests").body()) : before(e)).map(Rests::read);
    }

    /** What the demo's files say, for an outcome published in a run that began before outcomes said it themselves. */
    private Optional<JsonNode> before(Entry e) {
        JsonNode says = switch (e.address().name()) {
            case Books.SALES -> file("books.yaml").path("outcome").path("rests");
            case Popularity.TITLES -> file("popularity.yaml").path("outcome").path("rests");
            case "vat-worked-out" -> {
                JsonNode found = null;
                for (JsonNode change : file("accountant.yaml").path("changes")) {
                    found = change.path("entry").asText().equals(e.address().toString()) ? change.path("rests") : found;
                }
                yield found;
            }
            default -> null;
        };
        return Optional.ofNullable(says).filter(JsonNode::isObject);
    }

    /** What {@code uses.yaml} says: what each is called, and what isn't an outcome's to say. */
    JsonNode uses() {
        return file("uses.yaml");
    }

    private JsonNode file(String name) {
        Path file = env.resolve(name);
        try {
            return new ObjectMapper(new YAMLFactory()).readTree(Files.readString(file));
        } catch (IOException e) {
            throw new UncheckedIOException("can't read " + file, e);
        }
    }
}
