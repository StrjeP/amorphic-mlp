package dev.amorphic.forced;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.builds.Acceptance;
import dev.amorphic.builds.Acceptances;
import dev.amorphic.builds.Gate;
import dev.amorphic.builds.Run;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Decisions;
import java.time.Clock;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * For a service nothing here can patch, because the library is inside a supplier's: three ways out, what each costs, and
 * the one a person chose. An older version without the library must earn its place like any other build. Turning the
 * service off needs no evidence, since nothing answers. Accepting the risk leaves the hole open until a date, for that
 * build only. None is chosen for anybody, and choosing again replaces the last choice.
 */
final class WaysOut {

    /**
     * @param closes whether the hole is closed
     * @param costs  what it costs, in words
     * @param ready  whether it may be chosen today
     * @param shown  what its evidence says, or null where none is needed
     */
    record Way(String name, String does, boolean closes, String costs, boolean ready, String shown) {
    }

    /** One choice, kept in ways.jsonl; {@code until} is null except for an accepted risk. */
    record Choice(String service, String way, String by, String on, String until) {
    }

    record Ways(String service, String faces, String by, Choice chosen, List<Way> ways) {
    }

    private final Path records;
    private final String notice;
    private final Notices notices;
    private final Services services;
    private final Trials trials;
    private final Gate gate;
    private final Acceptances accepted;
    private final int atMostDays;
    private final Decisions log;
    private final Approvals approvals;
    private final List<Choice> choices = new ArrayList<>();

    WaysOut(Path env, Path records, String notice, Notices notices, Services services, Trials trials)
            throws IOException {
        this.records = records;
        this.notice = notice;
        this.notices = notices;
        this.services = services;
        this.trials = trials;
        JsonNode rules = new ObjectMapper(new YAMLFactory()).readTree(env.resolve("gate.yaml").toFile());
        this.gate = new Gate(rules.get("comparisons").asInt());
        this.atMostDays = rules.get("accept-at-most-days").asInt();
        this.accepted = new Acceptances(records.resolve("accepted.jsonl"), atMostDays);
        this.log = DecisionLog.open(records);
        this.approvals = new Approvals(log, Clock.systemUTC(), null);
        List<Choice> made = new ArrayList<>(DecisionLog.before(records, DecisionLog.WAYS_BEFORE, Choice.class));
        made.addAll(DecisionLog.own(log, DecisionLog.WAYS, Choice.class));
        for (Choice choice : made) {
            choices.add(choice);
            carryOut(choice);
        }
    }

    synchronized Ways of(String service) throws IOException {
        suppliers(service);
        int aDay = services.requests(service, trials.today().toString()).size();
        List<Way> ways = new ArrayList<>();
        Services.Service older = services.older(service);
        if (older != null) {
            Gate.Standing standing = standing(service, older);
            long byHand = services.requests(service, trials.today().toString()).stream()
                    .filter(one -> older.answer(one).equals(Services.BY_HAND)).count();
            ways.add(new Way("older", "go back to version " + older.build().realises().version().orElseThrow()
                    + ", from before the supplier's library", true,
                    byHand + " of today's " + aDay + " requests it can't do, so somebody does them by hand",
                    standing.state() == Gate.State.EARNED, words(standing)));
        }
        ways.add(new Way("off", "turn it off until the supplier has a fix", true,
                "all " + aDay + " requests a day are done by hand", true, null));
        ways.add(new Way("accept", "leave it running, and accept the risk until a date you name", false,
                "nothing by hand. The risk: " + notices.find(notice).says(), true, null));
        return new Ways(service, services.faces(service), notices.find(notice).by(), chosen(service).orElse(null), ways);
    }

    synchronized Choice choose(String service, String way, LocalDate until, String by) throws IOException {
        suppliers(service);
        LocalDate today = trials.today();
        switch (way) {
            case "older" -> {
                Services.Service older = services.older(service);
                if (older == null) {
                    throw new IllegalArgumentException("No older version of " + service + " was kept");
                }
                Gate.Standing standing = standing(service, older);
                if (standing.state() != Gate.State.EARNED) {
                    throw new IllegalArgumentException("The older " + service + " hasn't earned it: " + words(standing));
                }
            }
            case "off" -> { }
            case "accept" -> {
                if (until == null) {
                    throw new IllegalArgumentException("A risk is accepted until a date, " + atMostDays
                            + " days ahead at most: choose " + service + " accept "
                            + today.plusDays(Math.min(7, atMostDays)));
                }
                accepted.accept(new Acceptance(notice, service, services.original(service).build().hash(),
                        notices.find(notice).says(), by, today, until));
            }
            default -> throw new IllegalArgumentException("The ways out are older, off and accept, not " + way);
        }
        var choice = new Choice(service, way, by, today.toString(),
                way.equals("accept") ? until.toString() : null);
        approvals.on(choice.on()).byHand(by, way, null, service + ": " + way + (choice.until() == null ? ""
                : ", until " + choice.until()) + ".", List.of(), List.of(), DecisionLog.details(choice), false);
        choices.add(choice);
        carryOut(choice);
        return choice;
    }

    /** The last choice made about a service, whether or not it still holds. */
    synchronized Optional<Choice> chosen(String service) {
        return choices.stream().filter(one -> one.service().equals(service)).reduce((first, second) -> second);
    }

    /** The risk accepted for what serves now, if it still holds today. */
    synchronized Optional<Acceptance> accepted(String service) {
        return accepted.holding(notice, service, services.service(service).build().hash(), trials.today());
    }

    private void carryOut(Choice choice) throws IOException {
        switch (choice.way()) {
            case "older" -> services.serve(services.older(choice.service()));
            case "off" -> {
                if (!services.off().contains(choice.service())) {
                    services.turnOff(choice.service());
                }
            }
            default -> services.serve(services.original(choice.service()));
        }
    }

    /** Only a service with the library inside a supplier's has these ways; our own code is patched. */
    private void suppliers(String service) throws IOException {
        if (services.off().contains(service)) {
            return;
        }
        services.service(service);
        if (notices.find(notice, List.of(services.original(service))).contain().stream()
                .noneMatch(one -> one.way().size() > 1)) {
            throw new IllegalArgumentException(service + " has no supplier's library with the hole inside, so it needs "
                    + "no way out: anything of ours is patched");
        }
    }

    /**
     * The older version beside the original, on the recorded cases and everything the service has been sent so far. What
     * it says it can't do is not a wrong answer, and not evidence either: it is left out, and shown as a cost.
     */
    private Gate.Standing standing(String service, Services.Service older) throws IOException {
        Services.Service original = services.original(service);
        String hash = older.build().hash();
        List<List<String>> sent = new ArrayList<>();
        for (LocalDate day : services.daysTo(trials.today())) {
            sent.addAll(services.requests(service, day.toString()));
        }
        return gate.judge(List.of(run(hash, Run.Kind.CASES, trials.caseRequests(service), original, older),
                run(hash, Run.Kind.REPLAY, sent, original, older)));
    }

    private static Run run(String hash, Run.Kind kind, List<List<String>> requests, Services.Service original,
            Services.Service older) {
        return Run.of(hash, kind, null, requests.stream()
                .filter(one -> !older.answer(one).equals(Services.BY_HAND)).toList(), original::answer, older::answer);
    }

    private static String words(Gate.Standing standing) {
        return standing.compared() + " of the requests it can do compared (" + standing.needed() + " needed), "
                + (standing.differs().isEmpty() ? "none" : standing.differs().size() + "") + " answered differently";
    }
}
