package dev.amorphic.forced;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.builds.BuildLog;
import dev.amorphic.builds.EvidenceLog;
import dev.amorphic.builds.Gate;
import dev.amorphic.builds.Run;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
import dev.amorphic.approval.Decisions;
import java.time.Clock;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Patched builds on trial. The build serving goes on answering while the patched one is sent the same requests, and a
 * person may have it take over once it has earned that. A patch is a rewrite applied to a service (Patching), kept in
 * the run's records.
 *
 * <p>A patched build is always compared with the <em>original</em>, the one from before the notice, whose answers are
 * the right ones. Where a service is patched a second time, the build serving may be the faulty one.
 */
final class Trials {

    private static final LocalDate FIRST_DAY = LocalDate.of(2027, 3, 1);
    /** The longest word a person may ask of the original build, which may never come back from a very long date. */
    private static final int LONGEST = 16;

    /**
     * Something decided or done about a service's builds, kept in decisions.jsonl.
     *
     * @param rewrite the version of the rewrite it was about, or null
     * @param on      the day, in the story
     */
    record Decision(String action, String service, String build, String by, String rewrite, String on) {
    }

    /**
     * A patched build beside the one it would replace, and where it stands.
     *
     * @param serving  the build it would replace, or did
     * @param rewrite  the version of the rewrite that made it
     * @param recorded how many requests the service was sent before that it hasn't been compared on
     * @param again    whether it would replace a build that was itself patched
     * @param apart    for such a build, whether any case or request compared tells the two apart
     */
    record Trial(String service, String serving, String patched, String rewrite, Gate.Standing standing, int aDay,
            int recorded, boolean took, boolean again, boolean apart) {
    }

    record Compared(String service, int compared, int differ, boolean counted, List<Run.Difference> differs) {
    }

    record Day(List<Services.Sent> sent, List<Compared> compared) {
    }

    record Tried(String service, int cases, int wrong) {
    }

    /** A case somebody added, and what each build says to it; {@code onTrial} is null when there is none on trial. */
    record Added(String service, List<String> request, String should, String serving, String onTrial, boolean isNew) {
    }

    /**
     * A service that has been patched.
     *
     * @param original the build from before any patch
     * @param before   the build serving when this patch was made: the original, or an earlier patch
     */
    private record Held(Services.Service original, Services.Service before, Services.Service patched, String rewrite,
            boolean took) {
    }

    private final Path env;
    private final Path records;
    private final Services services;
    private final BuildLog builds;
    private final EvidenceLog evidence;
    private final Gate gate;
    private final Cases cases;
    private final Decisions log;
    private final Approvals approvals;
    private final Map<String, Held> held = new LinkedHashMap<>();
    /** The latest day whose requests have been sent, or null before the first. */
    private LocalDate sentTo;

    Trials(Path env, Path records, Services services) throws IOException {
        this.env = env;
        this.records = records;
        this.services = services;
        this.builds = new BuildLog(records.resolve("builds.jsonl"));
        this.evidence = new EvidenceLog(records.resolve("evidence.jsonl"));
        this.cases = new Cases(env, records);
        this.log = DecisionLog.open(records);
        this.approvals = new Approvals(log, Clock.systemUTC(), null);
        this.gate = new Gate(new ObjectMapper(new YAMLFactory()).readTree(env.resolve("gate.yaml").toFile())
                .get("comparisons").asInt());
        services.all().forEach(service -> builds.record(service.build()));
        Path days = records.resolve("days.txt");
        if (Files.exists(days)) {
            Files.readAllLines(days).stream().map(LocalDate::parse).forEach(this::reached);
        }
        restore();
    }

    /** Where a service's patched source is kept, for one version of the rewrite. */
    Path source(String service, String rewrite) {
        return records.resolve("patched").resolve(rewrite).resolve(service);
    }

    /**
     * Builds the patched source (already written to the run's records), runs its recorded cases and puts it on trial.
     * Where the service was patched before and this gives the very same build, nothing changes but the rewrite it
     * stands on.
     */
    synchronized Trial patch(String name, String rewrite) throws IOException {
        Held already = held.get(name);
        Services.Service patched = build(name, rewrite);
        String hash = patched.build().hash();
        if (already != null && already.patched().build().hash().equals(hash)) {
            decide(new Decision("unchanged", name, hash, "", rewrite, today().toString()));
            held.put(name, standsOn(already, rewrite));
            return trial(name);
        }
        decide(new Decision("patched", name, hash, "", rewrite, today().toString()));
        held.put(name, onTrial(already, patched, rewrite));
        tryCases(name);
        return trial(name);
    }

    /** The patched build on trial for a service, or null when there is none or it has taken over. */
    synchronized Services.Service waiting(String name) {
        Held trial = held.get(name);
        return trial == null || trial.took() ? null : trial.patched();
    }

    private Held onTrial(Held already, Services.Service patched, String rewrite) {
        Services.Service serving = services.service(patched.name());
        return new Held(already == null ? serving : already.original(), serving, patched, rewrite, false);
    }

    private static Held standsOn(Held held, String rewrite) {
        return new Held(held.original(), held.before(), held.patched(), rewrite, held.took());
    }

    /** A day's requests: each service answers, and a build on trial is compared on the same ones. */
    synchronized Day day(LocalDate day) throws IOException {
        List<Services.Sent> sent = services.day(day);
        Files.createDirectories(records);
        Files.writeString(records.resolve("days.txt"), day + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        reached(day);
        List<Compared> compared = new ArrayList<>();
        for (var entry : held.entrySet()) {
            Held trial = entry.getValue();
            if (trial.took()) {
                continue;
            }
            Run run = Run.of(trial.patched().build().hash(), Run.Kind.LIVE, day,
                    services.requests(entry.getKey(), day.toString()), trial.original()::answer, trial.patched()::answer);
            boolean counted = !comparedOn(trial, day) && evidence.record(run);
            compared.add(new Compared(entry.getKey(), run.compared(), run.differs().size(), counted, run.differs()));
        }
        return new Day(sent, compared);
    }

    /** The day it is in the story: the last one whose requests were sent. */
    synchronized LocalDate today() {
        return sentTo == null ? FIRST_DAY : sentTo;
    }

    private void reached(LocalDate day) {
        if (sentTo == null || day.isAfter(sentTo)) {
            sentTo = day;
        }
    }

    /**
     * Faster evidence, for a quiet service or a close deadline: the requests it was sent before, sent again to the
     * original and the patched build. A request already compared is not counted twice.
     */
    synchronized Trial replay(String name) throws IOException {
        Held trial = onTrial(name);
        if (recorded(name, trial) == 0) {
            throw new IllegalArgumentException("There are no earlier requests of " + name
                    + " that its patched build hasn't been compared on");
        }
        if (Files.exists(history(name)) && !comparedOn(trial, null)) {
            replay(trial, null, Services.requests(history(name)));
        }
        for (LocalDate day : earlier(trial)) {
            replay(trial, day, services.requests(name, day.toString()));
        }
        return trial(name);
    }

    private void replay(Held trial, LocalDate day, List<List<String>> requests) {
        evidence.record(Run.of(trial.patched().build().hash(), Run.Kind.REPLAY, day, requests, trial.original()::answer,
                trial.patched()::answer));
    }

    /** The days whose requests have been sent and that this build hasn't been compared on. */
    private List<LocalDate> earlier(Held trial) throws IOException {
        return sentTo == null ? List.of()
                : services.daysTo(sentTo).stream().filter(day -> !comparedOn(trial, day)).toList();
    }

    private boolean comparedOn(Held trial, LocalDate day) {
        return evidence.of(trial.patched().build().hash()).stream()
                .anyMatch(run -> run.kind() != Run.Kind.CASES && java.util.Objects.equals(run.day(), day));
    }

    private int recorded(String name, Held trial) throws IOException {
        int recorded = Files.exists(history(name)) && !comparedOn(trial, null)
                ? Services.requests(history(name)).size() : 0;
        for (LocalDate day : earlier(trial)) {
            recorded += services.requests(name, day.toString()).size();
        }
        return recorded;
    }

    synchronized Decision takeOver(String name, String by) throws IOException {
        Held trial = onTrial(name);
        Gate.Standing standing = standing(trial.patched());
        if (standing.state() != Gate.State.EARNED) {
            throw new IllegalArgumentException("The patched build of " + name + " hasn't earned it: " + switch (standing.state()) {
                case UNTRIED -> "its recorded cases haven't been run";
                case FAILED_CASES -> "it gets a recorded case wrong";
                case COMPARING -> standing.compared() + " of " + standing.needed() + " requests compared";
                case HELD -> "it answered " + standing.differs().size() + " request(s) differently";
                case EARNED -> "";
            });
        }
        var decision = new Decision("took-over", name, trial.patched().build().hash(), by, trial.rewrite(),
                today().toString());
        decide(decision);
        take(name);
        return decision;
    }

    /**
     * A person says the original was right about what a held build answered differently. Those requests join the
     * recorded cases, so every later build of the service must get them right. Returns them, the first caught first.
     */
    synchronized List<Run.Difference> caught(String name, String by) throws IOException {
        Held trial = onTrial(name);
        Gate.Standing standing = standing(trial.patched());
        if (standing.state() != Gate.State.HELD) {
            throw new IllegalArgumentException("The patched build of " + name + " has answered nothing differently "
                    + "from the original, so nothing has been caught");
        }
        List<Run.Difference> joined = new ArrayList<>();
        for (Run.Difference difference : standing.differs()) {
            if (cases.add(new Cases.Case(name, difference.request(), difference.wanted(),
                    "caught: a build made by rewrite " + trial.rewrite() + " said " + difference.got()))) {
                joined.add(difference);
            }
        }
        decide(new Decision("caught", name, trial.patched().build().hash(), by, trial.rewrite(),
                today().toString()));
        tryCases(name);
        return joined;
    }

    /** Adds a case a person thought of. Its right answer is the original build's, from before the notice. */
    synchronized Added addCase(String name, List<String> request, String by) throws IOException {
        Services.Service serving = services.service(name);
        Held patch = held.get(name);
        int fields = cases.of(name).get(0).request().size();
        if (request.size() != fields) {
            throw new IllegalArgumentException("A request to " + name + " has " + fields + " part(s), such as: "
                    + String.join(" ", cases.of(name).get(0).request()));
        }
        if (request.stream().flatMap(field -> Stream.of(field.split(" "))).anyMatch(word -> word.length() > LONGEST)) {
            throw new IllegalArgumentException("That is too long to ask the build from before the notice: a very long "
                    + "date is the hole, and it would never finish. To try it safely: hole " + name);
        }
        String should = (patch == null ? serving : patch.original()).answer(request);
        if (should.startsWith("failed: ")) {
            throw new IllegalArgumentException(name + " could not make sense of that (" + should.substring(8) + ")");
        }
        boolean isNew = cases.add(new Cases.Case(name, request, should, "added by " + by));
        if (patch != null) {
            tryCases(name);
        }
        return new Added(name, request, should, serving.answer(request),
                patch == null || patch.took() ? null : patch.patched().answer(request), isNew);
    }

    /** How many of a service's recorded cases, those caught included, a build that isn't on trial gets wrong. */
    synchronized Tried tried(String name, Path source) throws IOException {
        Services.Service build = services.load(name, source, name + "-" + source.getParent().getFileName());
        List<Cases.Case> its = cases.of(name);
        return new Tried(name, its.size(),
                (int) its.stream().filter(one -> !build.answer(one.request()).equals(one.answer())).count());
    }

    List<List<String>> caseRequests(String name) throws IOException {
        return cases.of(name).stream().map(Cases.Case::request).toList();
    }

    /** The whole hash of a service's patched build. */
    synchronized String hash(String name) {
        return held.get(name).patched().build().hash();
    }

    /** Everything decided so far, oldest first, as it was written down. */
    synchronized List<Decision> decisions() {
        return DecisionLog.own(log, DecisionLog.BUILDS, Decision.class);
    }

    /** What the governor proposes once a patched build has earned it: that it takes over. */
    static String takeOver(String service) {
        return "take-over-" + service;
    }

    synchronized List<Services.Sent> cases() throws IOException {
        return services.cases(cases);
    }

    synchronized List<Trial> all() throws IOException {
        List<Trial> all = new ArrayList<>();
        for (String name : held.keySet()) {
            all.add(trial(name));
        }
        return all;
    }

    private void tryCases(String name) throws IOException {
        Services.Service patched = held.get(name).patched();
        Map<List<String>, String> answers = new LinkedHashMap<>();
        cases.of(name).forEach(one -> answers.put(one.request(), one.answer()));
        evidence.record(Run.of(patched.build().hash(), Run.Kind.CASES, null, List.copyOf(answers.keySet()),
                answers::get, patched::answer));
    }

    private void take(String name) {
        Held trial = held.get(name);
        held.put(name, new Held(trial.original(), trial.before(), trial.patched(), trial.rewrite(), true));
        services.serve(trial.patched());
    }

    private Held onTrial(String name) {
        Held trial = held.get(name);
        if (trial == null) {
            throw new IllegalArgumentException(name + " has no patched build on trial");
        }
        if (trial.took()) {
            throw new IllegalArgumentException("The patched build of " + name + " has already taken over");
        }
        return trial;
    }

    private Trial trial(String name) throws IOException {
        Held trial = held.get(name);
        boolean again = trial.before() != trial.original();
        return new Trial(name, shortly(trial.before()), shortly(trial.patched()), trial.rewrite(),
                standing(trial.patched()), services.requests(name, today().toString()).size(), recorded(name, trial),
                trial.took(), again, again && apart(name, trial));
    }

    /** Whether a case or a request that has been compared is answered differently by the build this one would replace. */
    private boolean apart(String name, Held trial) throws IOException {
        List<List<String>> asked = new ArrayList<>(cases.of(name).stream().map(Cases.Case::request).toList());
        if (comparedOn(trial, null)) {
            asked.addAll(Services.requests(history(name)));
        }
        for (LocalDate day : services.daysTo(today())) {
            if (comparedOn(trial, day)) {
                asked.addAll(services.requests(name, day.toString()));
            }
        }
        return asked.stream().anyMatch(one -> !trial.before().answer(one).equals(trial.patched().answer(one)));
    }

    private static String shortly(Services.Service service) {
        return service.build().hash().substring(0, 8);
    }

    private Gate.Standing standing(Services.Service patched) {
        return gate.judge(evidence.of(patched.build().hash()));
    }

    private Services.Service build(String name, String rewrite) throws IOException {
        Path source = source(name, rewrite);
        services.service(name);
        if (!Files.isDirectory(source)) {
            throw new IllegalArgumentException("There is no patched source for " + name);
        }
        Services.Service patched = services.load(name, source, name + "-patched-" + rewrite);
        builds.record(patched.build());
        return patched;
    }

    private Path history(String name) {
        return env.resolve("requests").resolve("history").resolve(name + ".tsv");
    }

    /**
     * Records a decision in the one log, with this demo's record of it: a patch is made by hand; taking over is the
     * governor's proposal, made by the person who approves it; a catch turns it down.
     */
    private void decide(Decision decision) throws IOException {
        Approvals on = approvals.on(decision.on());
        String by = decision.by() == null || decision.by().isEmpty() ? null : decision.by();
        var details = DecisionLog.details(decision);
        switch (decision.action()) {
            case "took-over" -> {
                var answer = on.carryingOut(takeOver(decision.service()), List.of(proposal(decision,
                        "Its patched build has earned it.")), by, null, p -> new Approvals.Done(List.of(), details));
                if (answer instanceof Approvals.Answer.Refused refused) {
                    throw new IllegalStateException(refused.why());
                }
            }
            case "caught" -> on.decline(takeOver(decision.service()), List.of(proposal(decision,
                    "Its patched build answered differently from the original.")), by, null,
                    "The original was right about what the patched build answered differently.", details);
            default -> on.byHand(by, decision.action(), null, decision.service() + " was " + decision.action()
                    + " by rewrite " + decision.rewrite() + ".", List.of(), List.of(), details, false);
        }
    }

    private static dev.amorphic.approval.Proposal proposal(Decision decision, String why) {
        return new dev.amorphic.approval.Proposal(takeOver(decision.service()), decision.action(), null, why, List.of(),
                Approvers.anyone(), null, null, false);
    }

    /** After a restart, what had been patched is built again and what had taken over takes over. */
    private void restore() throws IOException {
        for (Decision decision : decisions()) {
            String name = decision.service();
            if (decision.rewrite() == null) {
                throw new IllegalStateException("These records were made by an earlier version of the demo; "
                        + "./demo down starts again");
            }
            switch (decision.action()) {
                case "patched" -> held.put(name, onTrial(held.get(name), build(name, decision.rewrite()),
                        decision.rewrite()));
                case "unchanged" -> held.put(name, standsOn(held.get(name), decision.rewrite()));
                default -> { }
            }
            if (!held.get(name).patched().build().hash().equals(decision.build())) {
                throw new IllegalStateException(name + "'s patched source has changed since build "
                        + decision.build().substring(0, 8) + " was recorded; ./demo down starts again");
            }
            if (decision.action().equals("took-over")) {
                take(name);
            }
        }
    }
}
