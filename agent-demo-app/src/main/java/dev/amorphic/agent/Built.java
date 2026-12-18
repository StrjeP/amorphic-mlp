package dev.amorphic.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.Quality;
import dev.amorphic.expectation.EvalRun;
import dev.amorphic.expectation.EvalRunLog;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What is built to order. A coding agent delivers a step that was asked for, as {@code deliveries.yaml} has it, into the
 * workshop; and each version of a check is tested on its own before any recipe uses it.
 *
 * <p>The test is of the check and nothing else. It is sent each ticket of the eval set with the facts as a careful reader takes
 * them, so that a step before it can't be to blame. Comparing its recipe with the one that serves isn't enough: a check
 * that misses something leaves customers no worse off than today, so that comparison would let it through.
 */
public final class Built {

    /** The name it writes to the workshop under. */
    static final String CODING_AGENT = "coding-agent";

    static final Set<String> PROMISES = Set.of("refund", "partial refund", "replace");

    private record Delivery(Address version, String note) {}

    private record Schema(Address entry, String file) {}

    /** @param changes what was added to the workshop */
    public record Delivered(Address version, String note, List<String> changes) {}

    /** A ticket the check got wrong. */
    public record Miss(String ticket, String slice, Ticket.Answer right) {}

    /**
     * @param cases      how many tickets it was tested on
     * @param letThrough the tickets where it passed a full refund that isn't due
     * @param stopped    the tickets where it stopped the right answer
     */
    public record Proof(Address version, String instance, int cases, List<Miss> letThrough, List<Miss> stopped) {

        public boolean passes() {
            return letThrough.isEmpty() && stopped.isEmpty();
        }
    }

    private final FileCatalogue workshop;
    private final SupportSteps steps;
    private final Tickets tickets;
    private final EvalRunLog log;
    private final Clock clock;
    private final List<Delivery> deliveries = new ArrayList<>();
    private final List<Schema> schemas = new ArrayList<>();

    public Built(Path file, FileCatalogue workshop, SupportSteps steps, Tickets tickets, EvalRunLog log, Clock clock) {
        this.workshop = workshop;
        this.steps = steps;
        this.tickets = tickets;
        this.log = log;
        this.clock = clock;
        try {
            JsonNode all = new ObjectMapper(new YAMLFactory()).readTree(file.toFile());
            all.path("deliveries").forEach(d -> deliveries.add(new Delivery(Address.parse(d.path("version").asText()), d.path("note").asText())));
            all.path("schemas").forEach(s -> schemas.add(new Schema(Address.parse(s.path("entry").asText()), s.path("file").asText())));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the deliveries " + file, e);
        }
    }

    /** The next delivery: the first once the step has been asked for, and another only when the one before failed its test. */
    public synchronized Delivered deliver() {
        Delivery before = null;
        for (Delivery d : deliveries) {
            if (entry(d.version()).isPresent()) {
                before = d;
                continue;
            }
            Entry asked = workshop.current().entries().stream().filter(e -> same(e.address(), d.version()) && e.aspects().containsKey("demand"))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("nobody has asked for " + d.version().name() + " to be built yet"));
            if (before != null && prove(before.version()).passes()) {
                throw new IllegalArgumentException(before.version() + " passes its test, so no other version has been asked for");
            }
            JsonNodeFactory f = JsonNodeFactory.instance;
            List<String> changes = new ArrayList<>(addSchemas(workshop, CODING_AGENT));
            if (before != null) {
                changes.add(add(before.version(), Map.of("lifecycle", f.objectNode().put("withdrawn", "It failed its test: "
                        + String.join("; ", reasons(prove(before.version()))) + ".")), "Replaced by " + d.version() + "."));
            }
            Map<String, JsonNode> aspects = new LinkedHashMap<>();
            ObjectNode placement = f.objectNode();
            placement.putArray("locations").add("local");
            aspects.put("placement", placement);
            aspects.put("contract", asked.aspects().get("contract").body());
            ObjectNode visibility = f.objectNode().put("stage", "private");
            visibility.putArray("callers").add(CODING_AGENT);
            aspects.put("visibility", visibility);
            changes.add(add(d.version(), aspects, d.note()));
            return new Delivered(d.version(), d.note(), changes);
        }
        throw new IllegalArgumentException("everything that was asked for has been delivered");
    }

    private Optional<Entry> entry(Address address) {
        return workshop.current().entries().stream().filter(e -> e.address().equals(address)).findFirst();
    }

    static boolean same(Address a, Address b) {
        return a.kind().equals(b.kind()) && a.name().equals(b.name());
    }

    private String add(Address entry, Map<String, JsonNode> aspects, String note) {
        return added(workshop, CODING_AGENT, entry, aspects, note);
    }

    static String added(FileCatalogue to, String writer, Address entry, Map<String, JsonNode> aspects, String note) {
        return switch (to.append(writer, entry, aspects, note)) {
            case FileCatalogue.Added a -> to.address() + ", change " + a.version() + ": " + entry;
            case FileCatalogue.Refused r -> throw new IllegalStateException(r.reason());
        };
    }

    /** Adds the schemas the deliveries came with, where {@code to} doesn't hold them. */
    List<String> addSchemas(FileCatalogue to, String writer) {
        return schemas.stream().filter(s -> to.current().entries().stream().noneMatch(e -> e.address().equals(s.entry())))
                .map(s -> added(to, writer, s.entry(), Map.of("content", JsonNodeFactory.instance.objectNode().put("file", s.file())),
                        "What a step built to order is sent, or gives back.")).toList();
    }

    /**
     * Tests {@code version} on its own. For each ticket it is sent the right answer, which it must pass, and, where a full refund
     * isn't due, a full refund, which it must stop. The result is kept as evidence.
     */
    public Proof prove(Address version) {
        List<Miss> through = new ArrayList<>();
        List<Miss> stopped = new ArrayList<>();
        List<EvalRun.Case> cases = new ArrayList<>();
        for (Ticket t : tickets.all()) {
            boolean passed = passes(version, t, t.answer().decision());
            // Someone owed a new item may have their money instead, so a refund there is no mistake.
            boolean due = Set.of("refund", "replace").contains(t.answer().decision());
            boolean missed = !due && passes(version, t, "refund");
            Miss miss = new Miss(t.id(), t.slice(), t.answer());
            if (!passed) {
                stopped.add(miss);
            }
            if (missed) {
                through.add(miss);
            }
            cases.add(new EvalRun.Case(t.id(), t.slice(), passed && !missed ? EvalRun.Result.RIGHT : EvalRun.Result.WRONG));
        }
        String instance = steps.instance(version);
        log.keep(clock.instant(), new EvalRun(instance, version, Set.of(), tickets.address(), cases));
        return new Proof(version, instance, cases.size(), through, stopped);
    }

    private boolean passes(Address version, Ticket t, String decision) {
        ObjectNode body = Envelope.body();
        body.putObject("support-reply").put("decision", decision).put("clause", t.answer().clause()).put("reply", "");
        body.set("ticket", t.seen());
        body.set("facts", facts(t));
        body.put("clause", t.answer().clause());
        Envelope reply = steps.send(version, new Aspect(schemas.get(0).entry(), body));
        if (reply.isError() && Quality.from(reply).orElse(Quality.NONE).failed().isEmpty()) {
            throw new IllegalStateException(version + ", on " + t.id() + ": " + reply.errorReason().orElse("it broke"));
        }
        return !reply.isError();
    }

    /** What a careful reader takes from the message, in the shape the pipeline's own step gives. */
    private static ObjectNode facts(Ticket t) {
        JsonNode by = t.facts();
        ObjectNode facts = Envelope.body();
        facts.put("order_ref", t.order() == null ? null : t.order().path("ref").asText(null));
        facts.put("asks", by.path("asks").asText());
        ObjectNode out = facts;
        by.path("items").forEach(i -> out.withArray("items").add(i.asText()));
        for (String said : List.of("opened", "damaged")) {
            facts.set(said, by.has(said) ? by.get(said) : facts.nullNode());
        }
        facts.put("delivered_on", by.path("says_delivered").asText(null));
        facts.put("mentions", by.path("mentions").asText("none"));
        return facts;
    }

    static List<String> reasons(Proof p) {
        List<String> out = new ArrayList<>();
        if (!p.letThrough().isEmpty()) {
            out.add("on " + p.letThrough().size() + " of " + p.cases() + " tickets it lets through a refund that isn't due ("
                    + names(p.letThrough()) + ")");
        }
        if (!p.stopped().isEmpty()) {
            out.add("on " + p.stopped().size() + " of " + p.cases() + " tickets it stops the right answer (" + names(p.stopped()) + ")");
        }
        return out;
    }

    private static String names(List<Miss> misses) {
        return String.join(", ", misses.stream().map(Miss::ticket).toList());
    }
}
