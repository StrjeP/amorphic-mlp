package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.expectation.Expectation;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The governor for the report's deliveries (slice 7): it reads how each night stands against the expectations, and
 * proposes what their policies say. A recipe on trial that met its expectation the nights it needs is proposed for
 * publishing (its happy path, {@code promote}); one whose own report was wrong is proposed for withdrawal, with the
 * evidence as its reason (decision 22). A late night only holds: it stops the count, and nothing is proposed.
 *
 * <p>A person approves. Approving appends the catalogue changes, as the governor, and moves the names: publishing
 * makes the live name show the report the trial already delivered, and the old recipe swaps into shadow as the
 * fallback; nothing is rebuilt. Falling back is the same change in reverse, allowed without a proposal, and recorded
 * with who did it. Every decision is appended to the decisions log.
 *
 * <p>For now this lives in the demo; its rules move to the framework's governor once they are settled.
 */
public final class Governance {

    static final String GOVERNOR = "governor";

    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private static final JsonNodeFactory F = JsonNodeFactory.instance;
    private static final Set<String> RECIPE_ASPECTS = Set.of("about", "recipe", "plan");

    private final FileCatalogue published;
    private final FileCatalogue workshop;
    private final Deliveries deliveries;
    private final DeliveryLog log;
    private final Path file;
    private final Clock clock;
    private final List<Decision> held = new ArrayList<>();

    public Governance(FileCatalogue published, FileCatalogue workshop, Deliveries deliveries, DeliveryLog log,
            Path file, Clock clock) {
        this.published = published;
        this.workshop = workshop;
        this.deliveries = deliveries;
        this.log = log;
        this.file = file;
        this.clock = clock;
        if (file != null && Files.exists(file)) {
            try {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (!line.isBlank()) {
                        held.add(JSON.readValue(line, Decision.class));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't read the decisions back from " + file, e);
            }
        }
    }

    /** One catalogue change a decision makes: which catalogue, which entry, the aspects it sets, and why. */
    public record Change(String catalogue, String entry, Map<String, JsonNode> aspects, String note) {}

    /** A name moved by a decision: the environment, and the dataset it shows now (already made). */
    public record Move(String environment, String night, String dataset, String from) {}

    /**
     * What the governor proposes: {@code publish} or {@code withdraw} the recipe in shadow, why, the evidence it rests
     * on, the catalogue changes approving it makes and the names it moves.
     */
    public record Proposal(String id, String kind, String recipe, String why, List<String> evidence,
            List<Change> changes, List<Move> moves) {}

    /**
     * A decision, as recorded: when, by whom, what and why, the evidence, the catalogue changes made (each named with
     * its catalogue and change number), the names moved, and what was rebuilt (nothing).
     */
    public record Decision(Instant at, String by, String kind, String recipe, String why, List<String> evidence,
            List<String> changes, List<Move> moves, String rebuilt) {}

    /** What approving did: the decision, or why it was refused. */
    public record Outcome(Decision decision, String refused) {}

    /** What the governor proposes now. */
    public List<Proposal> proposals() {
        published.check();
        workshop.check();
        Deliveries.View view = deliveries.view(null);
        Deliveries.Trial trial = view.trial();
        if (trial == null || !"trial".equals(trial.role())) {
            return List.of();
        }
        Address recipe = Address.parse(trial.recipe());
        Optional<Deliveries.Night> last = view.nights().stream().filter(n -> n.shadow() != null
                && !"waiting".equals(n.shadow().state()) && !"chasing".equals(n.shadow().state()))
                .reduce((a, b) -> b);
        if (last.isPresent() && "breached".equals(last.get().shadow().state()) && wrong(last.get())) {
            return List.of(withdraw(recipe, last.get()));
        }
        if (trial.ready()) {
            return List.of(publish(recipe, trial, view));
        }
        return List.of();
    }

    /** Whether the night's breach was about the trial's own report (wrong, or failing its quality), not lateness. */
    private static boolean wrong(Deliveries.Night n) {
        return n.shadow().reasons().stream().anyMatch(r -> !r.startsWith("arrived at") && !r.startsWith("nothing by"));
    }

    private Proposal publish(Address recipe, Deliveries.Trial trial, Deliveries.View view) {
        Address serving = deliveries.servingRecipe();
        List<Deliveries.Night> matched = view.nights().subList(view.nights().size() - trial.metInARow(),
                view.nights().size());
        Deliveries.Night lastNight = matched.get(matched.size() - 1);
        List<String> evidence = new ArrayList<>();
        evidence.add("met its expectation " + trial.metInARow() + " nights in a row, " + matched.get(0).night()
                + " to " + lastNight.night() + ", of " + trial.needed() + " needed");
        evidence.add("each night the same report as live's, by hash, and the quality facts matching");
        evidence.add("on " + lastNight.night() + " it delivered " + lastNight.shadow().dataset() + ", hash "
                + lastNight.shadow().hash().substring(0, 12));
        Map<String, JsonNode> aspects = new LinkedHashMap<>(recipeAspects(recipe));
        aspects.put("visibility", F.objectNode().put("stage", "everyone"));
        Expectation live = deliveries.expectation(serving);
        if (live != null) {
            aspects.put("expectation", live.json());
        }
        List<Change> changes = List.of(
                new Change(PipelineConfig.CATALOGUE.toString(), recipe.toString(), aspects,
                        "Published: met its expectation " + trial.metInARow() + " nights in a row in shadow."),
                new Change(PipelineConfig.CATALOGUE.toString(), serving.toString(),
                        Map.of("visibility", F.objectNode().put("stage", "shadow")),
                        "Kept in shadow as the fallback for " + recipe.version().orElseThrow() + "."));
        return new Proposal("publish-" + recipe.version().orElseThrow(), "publish", recipe.toString(),
                "Its happy path: promote. Publishing makes the live name show the report it already delivered.",
                evidence, changes, swap(view));
    }

    private Proposal withdraw(Address recipe, Deliveries.Night night) {
        String reason = "On " + night.night() + ": " + String.join("; ", night.shadow().reasons()) + ".";
        List<String> evidence = new ArrayList<>(night.shadow().reasons().stream().map(r -> night.night() + ": " + r)
                .toList());
        if (night.match() != null) {
            evidence.add(night.night() + ": live delivered " + night.live().dataset() + ", the trial "
                    + night.shadow().dataset() + (night.match().sameReport() ? ", the same report"
                            : ", " + (night.match().rowsOnlyLive() + night.match().rowsOnlyShadow())
                                    + " rows differing"));
        }
        Map<String, JsonNode> aspects = new LinkedHashMap<>();
        aspects.put("lifecycle", F.objectNode().put("withdrawn", reason));
        return new Proposal("withdraw-" + recipe.version().orElseThrow(), "withdraw", recipe.toString(),
                "Its own report was wrong, so it is withdrawn with the evidence as its reason; the planner won't offer"
                        + " the same plan again (decision 22).",
                evidence, holders(recipe).stream().map(c -> new Change(c, recipe.toString(), aspects,
                        "Withdrawn: " + reason)).toList(),
                List.of());
    }

    /** The catalogues holding an entry for {@code recipe}: the workshop, and the published one once it has been there. */
    private List<String> holders(Address recipe) {
        List<String> out = new ArrayList<>();
        if (workshop.current().entries().stream().anyMatch(e -> e.address().equals(recipe))) {
            out.add(PipelineConfig.WORKSHOP.toString());
        }
        if (published.current().entries().stream().anyMatch(e -> e.address().equals(recipe))) {
            out.add(PipelineConfig.CATALOGUE.toString());
        }
        return out;
    }

    /** Live shows shadow's latest report, and shadow live's: both already made. */
    private List<Move> swap(Deliveries.View view) {
        List<Move> moves = new ArrayList<>();
        Address location = deliveries.location();
        Optional<Delivery> live = log.shows(location, Delivery.LIVE);
        Optional<Delivery> shadow = log.shows(location, Delivery.SHADOW);
        if (live.isPresent() && shadow.isPresent()) {
            moves.add(new Move(Delivery.LIVE, shadow.get().cycle(), shadow.get().dataset().id().toString(),
                    live.get().dataset().id().toString()));
            moves.add(new Move(Delivery.SHADOW, live.get().cycle(), live.get().dataset().id().toString(),
                    shadow.get().dataset().id().toString()));
        }
        return moves;
    }

    private Map<String, JsonNode> recipeAspects(Address recipe) {
        Map<String, JsonNode> out = new LinkedHashMap<>();
        for (FileCatalogue c : List.of(workshop, published)) {
            for (Entry e : c.current().entries()) {
                if (e.address().equals(recipe)) {
                    e.aspects().forEach((name, aspect) -> {
                        if (RECIPE_ASPECTS.contains(name)) {
                            out.put(name, aspect.body());
                        }
                    });
                }
            }
        }
        return out;
    }

    /** Approves proposal {@code id} as {@code by}: refused if the governor no longer proposes it. */
    public synchronized Outcome approve(String id, String by) {
        Optional<Proposal> p = proposals().stream().filter(x -> x.id().equals(id)).findFirst();
        if (p.isEmpty()) {
            return new Outcome(null, "nothing proposed as " + id + " now; ./demo propose says what is");
        }
        Proposal proposal = p.get();
        return apply(by, proposal.kind(), proposal.recipe(), proposal.why(), proposal.evidence(), proposal.changes(),
                proposal.moves());
    }

    /**
     * Falls back, as {@code by}, for {@code why}: the recipe serving goes back into shadow, the one held there as the
     * fallback serves again, and the live name shows the fallback's latest report at once. Allowed without a proposal.
     */
    public synchronized Outcome fallBack(String by, String why) {
        published.check();
        workshop.check();
        Deliveries.View view = deliveries.view(null);
        Deliveries.Trial held = view.trial();
        if (held == null || !"fallback".equals(held.role())) {
            return new Outcome(null, "no fallback is held in shadow to fall back to");
        }
        Address serving = deliveries.servingRecipe();
        Address fallback = Address.parse(held.recipe());
        Expectation trial = trialExpectation(serving);
        Map<String, JsonNode> back = new LinkedHashMap<>();
        back.put("visibility", F.objectNode().put("stage", "shadow"));
        if (trial != null) {
            back.put("expectation", trial.json());
        }
        List<Change> changes = List.of(
                new Change(PipelineConfig.CATALOGUE.toString(), fallback.toString(),
                        Map.of("visibility", F.objectNode().put("stage", "everyone")),
                        "Serving again: fallen back to by " + by + "."),
                new Change(PipelineConfig.CATALOGUE.toString(), serving.toString(), back,
                        "Back in shadow after a fallback by " + by + ": it earns its way in again."));
        String reason = why == null || why.isBlank() ? "Fallen back by hand."
                : why.endsWith(".") || why.endsWith("!") || why.endsWith("?") ? why : why + ".";
        return apply(by, "fall-back", serving.toString(), reason,
                List.of("the live name showed " + view.shows().stream().filter(s -> s.environment().equals("live"))
                        .map(Deliveries.Shows::dataset).findFirst().orElse("nothing")),
                changes, swap(view));
    }

    /** The trial expectation {@code recipe} had in the workshop, to earn its way back: its match and policies. */
    private Expectation trialExpectation(Address recipe) {
        return workshop.current().entries().stream().filter(e -> e.address().equals(recipe))
                .filter(e -> e.aspects().containsKey("expectation"))
                .map(e -> Expectation.read(e.aspects().get("expectation").body())).reduce((a, b) -> b).orElse(null);
    }

    private Outcome apply(String by, String kind, String recipe, String why, List<String> evidence,
            List<Change> changes, List<Move> moves) {
        List<String> made = new ArrayList<>();
        for (Change c : changes) {
            FileCatalogue to = c.catalogue().equals(PipelineConfig.WORKSHOP.toString()) ? workshop : published;
            switch (to.append(GOVERNOR, Address.parse(c.entry()), c.aspects(), c.note() + " Approved by " + by + ".")) {
                case FileCatalogue.Added a -> made.add(c.catalogue() + " change " + a.position() + ": " + c.entry()
                        + ", " + String.join(" and ", c.aspects().keySet()));
                case FileCatalogue.Refused r -> {
                    return new Outcome(null, c.catalogue() + " refused the change to " + c.entry() + ": " + r.reason()
                            + (made.isEmpty() ? "" : " (made before it: " + String.join("; ", made) + ")"));
                }
            }
        }
        Address location = deliveries.location();
        for (Move m : moves) {
            log.deliveries().stream().filter(d -> d.dataset().id().toString().equals(m.dataset())).findFirst()
                    .ifPresent(d -> log.append(new Delivery(location, m.environment(), d.cycle(), d.dataset(),
                            d.recipe(), d.run(), d.at(), d.quality())));
        }
        Decision decision = new Decision(clock.instant(), by, kind, recipe, why, evidence, made, moves,
                moves.isEmpty() ? "nothing" : "nothing: the names show reports already made");
        record(decision);
        return new Outcome(decision, null);
    }

    /** Every decision recorded, oldest first. */
    public synchronized List<Decision> decisions() {
        return List.copyOf(held);
    }

    private void record(Decision d) {
        held.add(d);
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, JSON.writeValueAsString(d) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("can't record the decision in " + file, e);
        }
    }
}
