package dev.amorphic.agent;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.expectation.Agreement;
import dev.amorphic.expectation.Comparison;
import dev.amorphic.expectation.EvalRun;
import dev.amorphic.expectation.EvalRunLog;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Reads the wording of replies: would it send this one as it stands? Which version is asked, and what it must show before
 * its verdicts count, are in the catalogue, in the comparison of {@code support-reply}. What it shows is how far it
 * agrees with a person, on replies both have read ({@code judge/}) and it had not seen before (decisions 29 to 34).
 */
public final class Judge {

    private static final Address REQUEST = Address.parse("pkg:schema/judge-request@1.0");
    private static final String NONE = "none";

    /** @param problem the first thing wrong with the reply, or null if it can be sent */
    public record Verdict(String finding, String problem) {

        static Verdict of(JsonNode answer) {
            String problem = answer.path("problem").asText();
            return new Verdict(answer.path("finding").asText(), NONE.equals(problem) ? null : problem);
        }

        public boolean fit() {
            return problem == null;
        }
    }

    /** A reply the person and the judge differ on. */
    public record Difference(String id, String ticket, String person, Verdict judge, String reply) {}

    /**
     * What one version has shown.
     *
     * @param withdrawn why it is withdrawn, or null
     * @param asked     whether it is the version the comparison names
     * @param replies   how many replies it is tested on, marked or not
     * @param trusted   whether it meets the bar on every one of them
     */
    public record Evidence(Address judge, String instance, String withdrawn, boolean asked, int round, int replies,
            int compared, int agreed, int unfit, int caught, Agreement.Bar bar, boolean trusted, List<Difference> differ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Marked(@JsonProperty("case") String id, int round, String ticket, int run,
            String decision, Integer clause, String reply) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Mark(@JsonProperty("case") String id, String problem) {}

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Comparison comparison;
    private final Catalogue catalogue;
    private final SupportSteps steps;
    private final Tickets tickets;
    private final List<Marked> replies;
    private final Map<String, String> marks;
    private final Address marked;
    private final EvalRunLog log;
    private final Clock clock;

    /** @param folder where the replies to mark, and the marks, are */
    public Judge(Comparison comparison, Catalogue catalogue, SupportSteps steps, Tickets tickets, Path folder, EvalRunLog log,
            Clock clock) {
        if (comparison.judged() == null) {
            throw new IllegalArgumentException("the comparison names no judge");
        }
        this.comparison = comparison;
        this.catalogue = catalogue;
        this.steps = steps;
        this.tickets = tickets;
        this.replies = read(folder.resolve("replies.jsonl"), Marked.class);
        Path marks = folder.resolve("marks.jsonl");
        this.marks = read(marks, Mark.class).stream().collect(Collectors.toMap(Mark::id, Mark::problem));
        try {
            this.marked = Address.parse("pkg:evals/marked-replies@1.0").with("hash", Tickets.hash(Files.readAllBytes(marks)));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + marks, e);
        }
        this.log = log;
        this.clock = clock;
    }

    private static <T> List<T> read(Path file, Class<T> type) {
        List<T> out = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(file)) {
                out.add(JSON.readValue(line, type));
            }
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(file + ", line " + (out.size() + 1) + ": " + e.getOriginalMessage(), e);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
        return out;
    }

    /** How two replies are compared. */
    public Comparison comparison() {
        return comparison;
    }

    /** What the judge said of a reply, or empty if it hasn't been recorded reading it. Only a reply with the right decision is judged. */
    public Optional<Verdict> verdict(Ticket ticket, int run, JsonNode reply) {
        return ask(comparison.judged().by(), ticket, run, reply);
    }

    private Optional<Verdict> ask(Address version, Ticket ticket, int run, JsonNode reply) {
        ObjectNode body = Envelope.body();
        body.putObject("recording").put("ticket", ticket.id()).put("run", run);
        body.set("ticket", ticket.seen());
        JsonNode delivered = ticket.order() == null ? null : ticket.order().get("delivered");
        if (delivered != null && !delivered.isNull()) {
            // Counting days is a job for code, not a model.
            body.put("days_since_delivery",
                    ChronoUnit.DAYS.between(LocalDate.parse(delivered.asText()), LocalDate.parse(ticket.received())));
        }
        for (String field : List.of("decision", "clause", "reply")) {
            body.set(field, reply.path(field));
        }
        return steps.ask(version, new Aspect(REQUEST, body)).map(Verdict::of);
    }

    /** Whether the judge's verdicts count. */
    public boolean trusted() {
        return evidence(comparison.judged().by(), null).trusted();
    }

    /** What every version of the judge has shown, oldest first. */
    public List<Evidence> evidence() {
        Address any = Address.of(comparison.judged().by().kind(), comparison.judged().by().name());
        return catalogue.capabilities().values().stream()
                .flatMap(c -> c.versions() == null ? Stream.empty() : c.versions().stream())
                .filter(v -> any.matches(v.address())).map(v -> evidence(v.address(), v.withdrawn())).toList();
    }

    private Evidence evidence(Address version, String withdrawn) {
        int round = steps.testedOn(version);
        List<Marked> test = replies.stream().filter(r -> r.round() == round).toList();
        List<Agreement.Case> cases = new ArrayList<>();
        Map<String, Difference> differ = new HashMap<>();
        for (Marked m : test) {
            String person = marks.get(m.id());
            Optional<Verdict> verdict = ask(version, tickets.ticket(m.ticket()).orElseThrow(), m.run(), JSON.valueToTree(m));
            if (person == null || verdict.isEmpty()) {
                continue;
            }
            cases.add(new Agreement.Case(m.id(), person.equals(NONE), verdict.get().fit()));
            differ.put(m.id(), new Difference(m.id(), m.ticket(), person.equals(NONE) ? null : person, verdict.get(), m.reply()));
        }
        Agreement agreement = new Agreement(cases);
        keep(version, agreement);
        Agreement.Bar bar = comparison.judged().bar();
        return new Evidence(version, steps.instance(version), withdrawn, comparison.judged().by().matches(version), round,
                test.size(), cases.size(), agreement.agreed(), agreement.unfit(), agreement.caught(), bar,
                cases.size() == test.size() && agreement.meets(bar),
                agreement.differ().stream().map(c -> differ.get(c.id())).toList());
    }

    /** The judge's answers are evidence like any other's: right where the person said the same, sliced by what they said. */
    private void keep(Address version, Agreement agreement) {
        String instance = steps.instance(version);
        Function<Agreement.Case, EvalRun.Result> result = c -> c.person() == c.judge() ? EvalRun.Result.RIGHT : EvalRun.Result.WRONG;
        EvalRun run = new EvalRun(instance, steps.realises(version), Set.of(), marked, agreement.cases().stream()
                .map(c -> new EvalRun.Case(c.id(), c.person() ? "would send" : "would not send", result.apply(c))).toList());
        log.keep(clock.instant(), run);
    }
}
