package dev.amorphic.forced;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.builds.BuildLog;
import dev.amorphic.builds.EvidenceLog;
import dev.amorphic.builds.Gate;
import dev.amorphic.builds.Run;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Patched builds on trial. The build serving goes on answering while the patched one is sent the same requests, and a
 * person may have it take over once it has earned that. A patch is a rewrite applied to a service (Patching), kept in
 * the run's records.
 */
final class Trials {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** Something decided or done about a service's builds, kept in decisions.jsonl. */
    record Decision(String action, String service, String build, String by) {
    }

    /** A patched build beside the one it would replace, and where it stands. */
    record Trial(String service, String serving, String patched, Gate.Standing standing, int aDay, int recorded,
            boolean took) {
    }

    record Compared(String service, int compared, int differ, boolean counted, List<Run.Difference> differs) {
    }

    record Day(List<Services.Sent> sent, List<Compared> compared) {
    }

    /** A patched build and, once it has taken over, the one it replaced. */
    private record Held(Services.Service patched, Services.Service replaced) {
    }

    private final Path env;
    private final Path records;
    private final Services services;
    private final BuildLog builds;
    private final EvidenceLog evidence;
    private final Gate gate;
    private final Map<String, Held> held = new LinkedHashMap<>();
    private String lastDay = "2027-03-01";

    Trials(Path env, Path records, Services services) throws IOException {
        this.env = env;
        this.records = records;
        this.services = services;
        this.builds = new BuildLog(records.resolve("builds.jsonl"));
        this.evidence = new EvidenceLog(records.resolve("evidence.jsonl"));
        this.gate = new Gate(new ObjectMapper(new YAMLFactory()).readTree(env.resolve("gate.yaml").toFile())
                .get("comparisons").asInt());
        services.all().forEach(service -> builds.record(service.build()));
        restore();
    }

    /** Builds the patched source (already written to the run's records), runs its recorded cases and puts it on trial. */
    synchronized Trial patch(String name) throws IOException {
        Held already = held.get(name);
        if (already != null) {
            return trial(name);
        }
        Services.Service patched = build(name);
        decide(new Decision("patched", name, patched.build().hash(), ""));
        held.put(name, new Held(patched, null));
        evidence.record(Run.of(patched.build().hash(), Run.Kind.CASES, null,
                Services.requests(cases(name)), answers(cases(name))::get, patched::answer));
        return trial(name);
    }

    /** A day's requests: each service answers, and a build on trial is compared on the same ones. */
    synchronized Day day(LocalDate day) throws IOException {
        List<Services.Sent> sent = services.day(day);
        List<Compared> compared = new ArrayList<>();
        for (var entry : held.entrySet()) {
            if (entry.getValue().replaced() != null) {
                continue;
            }
            String name = entry.getKey();
            Services.Service patched = entry.getValue().patched();
            Run run = Run.of(patched.build().hash(), Run.Kind.LIVE, day, services.requests(name, day.toString()),
                    services.service(name)::answer, patched::answer);
            boolean counted = evidence.record(run);
            compared.add(new Compared(name, run.compared(), run.differs().size(), counted, run.differs()));
        }
        lastDay = day.toString();
        return new Day(sent, compared);
    }

    /** For a quiet service: the requests it was sent before, sent again to the serving and the patched build. */
    synchronized Trial replay(String name) throws IOException {
        Held trial = onTrial(name);
        Path file = history(name);
        if (!Files.exists(file)) {
            throw new IllegalArgumentException("No earlier requests of " + name + " were recorded");
        }
        evidence.record(Run.of(trial.patched().build().hash(), Run.Kind.REPLAY, null, Services.requests(file),
                services.service(name)::answer, trial.patched()::answer));
        return trial(name);
    }

    synchronized Decision takeOver(String name, String by) throws IOException {
        Held trial = onTrial(name);
        Gate.Standing standing = standing(trial.patched());
        if (standing.state() != Gate.State.EARNED) {
            throw new IllegalArgumentException(name + "'s patched build hasn't earned it: " + switch (standing.state()) {
                case UNTRIED -> "its recorded cases haven't been run";
                case FAILED_CASES -> "it gets a recorded case wrong";
                case COMPARING -> standing.compared() + " of " + standing.needed() + " requests compared";
                case HELD -> "it answered " + standing.differs().size() + " request(s) differently";
                case EARNED -> "";
            });
        }
        var decision = new Decision("took-over", name, trial.patched().build().hash(), by);
        decide(decision);
        take(name);
        return decision;
    }

    synchronized List<Trial> all() throws IOException {
        List<Trial> all = new ArrayList<>();
        for (String name : held.keySet()) {
            all.add(trial(name));
        }
        return all;
    }

    private void take(String name) {
        Held trial = held.get(name);
        held.put(name, new Held(trial.patched(), services.service(name)));
        services.serve(trial.patched());
    }

    private Held onTrial(String name) {
        Held trial = held.get(name);
        if (trial == null) {
            throw new IllegalArgumentException(name + " has no patched build on trial");
        }
        if (trial.replaced() != null) {
            throw new IllegalArgumentException(name + "'s patched build has already taken over");
        }
        return trial;
    }

    private Trial trial(String name) throws IOException {
        Held trial = held.get(name);
        Services.Service before = trial.replaced() != null ? trial.replaced() : services.service(name);
        int aDay = services.requests(name, lastDay).size();
        int recorded = Files.exists(history(name)) ? Services.requests(history(name)).size() : 0;
        return new Trial(name, before.build().hash().substring(0, 8), trial.patched().build().hash().substring(0, 8),
                standing(trial.patched()), aDay, recorded, trial.replaced() != null);
    }

    private Gate.Standing standing(Services.Service patched) {
        return gate.judge(evidence.of(patched.build().hash()));
    }

    private Services.Service build(String name) throws IOException {
        Path source = records.resolve("patched").resolve(name);
        services.service(name);
        if (!Files.isDirectory(source)) {
            throw new IllegalArgumentException("There is no patched source for " + name);
        }
        Services.Service patched = services.load(name, source, name + "-patched");
        builds.record(patched.build());
        return patched;
    }

    private Path cases(String name) {
        return env.resolve("services").resolve(name).resolve("cases.tsv");
    }

    private Path history(String name) {
        return env.resolve("requests").resolve("history").resolve(name + ".tsv");
    }

    /** Each recorded case's right answer, by its request. */
    private static Map<List<String>, String> answers(Path cases) throws IOException {
        Map<List<String>, String> answers = new java.util.HashMap<>();
        for (String line : Files.readAllLines(cases)) {
            List<String> fields = List.of(line.split("\t"));
            answers.put(fields.subList(0, fields.size() - 1), fields.get(fields.size() - 1));
        }
        return answers;
    }

    private void decide(Decision decision) throws IOException {
        Files.createDirectories(records);
        Files.writeString(records.resolve("decisions.jsonl"), JSON.writeValueAsString(decision) + "\n",
                StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** After a restart, what had been patched is built again and what had taken over takes over. */
    private void restore() throws IOException {
        Path file = records.resolve("decisions.jsonl");
        if (!Files.exists(file)) {
            return;
        }
        for (String line : Files.readAllLines(file)) {
            Decision decision = JSON.readValue(line, Decision.class);
            if (decision.action().equals("patched")) {
                held.put(decision.service(), new Held(build(decision.service()), null));
            }
            Held trial = held.get(decision.service());
            if (trial == null || !trial.patched().build().hash().equals(decision.build())) {
                throw new IllegalStateException(decision.service() + "'s patched source has changed since build "
                        + decision.build().substring(0, 8) + " was recorded; ./demo down starts again");
            }
            if (decision.action().equals("took-over")) {
                take(decision.service());
            }
        }
    }
}
