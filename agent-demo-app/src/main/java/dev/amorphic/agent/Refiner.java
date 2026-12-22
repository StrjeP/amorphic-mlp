package dev.amorphic.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * An agent that reads what a step got wrong and writes the step's next prompt (slice 3). It was asked beforehand, by
 * {@code scripts/refine.py}, and {@code refinements.yaml} has what it proposed; here it puts each proposal in the workshop,
 * private to it. From there a proposal is judged as any new version is: that the refiner wrote it counts for nothing.
 */
public final class Refiner {

    /** The name it writes to the workshop under. */
    static final String NAME = "refiner";

    /**
     * @param after    the version whose mistakes it was written from
     * @param finding  what the refiner says those have in common
     * @param note     what it says it changed
     * @param shown    the tickets it was shown
     * @param heldBack the others of the same mistakes, which it wasn't
     */
    public record Refinement(Address version, Address after, String finding, String note, List<String> shown, List<String> heldBack) {}

    /** @param changes what was added to the workshop */
    public record Proposed(Refinement refinement, List<String> changes) {}

    private final FileCatalogue published;
    private final FileCatalogue workshop;
    private final List<Refinement> refinements = new ArrayList<>();

    public Refiner(Path file, FileCatalogue published, FileCatalogue workshop) {
        this.published = published;
        this.workshop = workshop;
        try {
            new ObjectMapper(new YAMLFactory()).readTree(file.toFile()).path("refinements").forEach(r -> refinements.add(
                    new Refinement(Address.parse(r.path("version").asText()), Address.parse(r.path("after").asText()),
                            r.path("finding").asText(), r.path("note").asText(), texts(r.path("shown")), texts(r.path("held-back")))));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the refinements " + file, e);
        }
    }

    private static List<String> texts(JsonNode list) {
        List<String> out = new ArrayList<>();
        list.forEach(t -> out.add(t.asText()));
        return List.copyOf(out);
    }

    /** Puts the next proposal in the workshop, promising what the version it follows promises. */
    public synchronized Proposed propose() {
        if (refinements.isEmpty()) {
            throw new IllegalArgumentException("the refiner has proposed nothing yet: scripts/refine.py asks it, which needs a key of your own");
        }
        Refinement next = refinements.stream().filter(r -> entry(r.version()).isEmpty()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("everything the refiner proposed is in the workshop"));
        JsonNode contract = entry(next.after()).filter(e -> e.aspects().containsKey("contract"))
                .map(e -> e.aspects().get("contract").body()).orElseThrow(() -> new IllegalStateException(next.version() + " follows "
                + next.after() + ", which neither catalogue has a contract for"));
        JsonNodeFactory f = JsonNodeFactory.instance;
        Map<String, JsonNode> aspects = new LinkedHashMap<>();
        ObjectNode placement = f.objectNode();
        placement.putArray("locations").add("local");
        aspects.put("placement", placement);
        aspects.put("contract", contract);
        ObjectNode visibility = f.objectNode().put("stage", "private");
        visibility.putArray("callers").add(NAME);
        aspects.put("visibility", visibility);
        String note = next.note() + " Written from " + next.shown().size() + " tickets that " + next.after().name() + "@"
                + next.after().version().orElseThrow() + " got wrong: " + String.join(", ", next.shown()) + "."
                + (next.heldBack().isEmpty() ? "" : " Not shown " + next.heldBack().size() + " others of the same kind.");
        return new Proposed(next, List.of(Built.added(workshop, NAME, next.version(), aspects, note)));
    }

    /** {@code version}, from whichever catalogue has it. */
    private Optional<Entry> entry(Address version) {
        return Stream.of(published, workshop).flatMap(c -> c.current().entries().stream())
                .filter(e -> e.address().equals(version)).findFirst();
    }
}
