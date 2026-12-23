package dev.amorphic.forced;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Panel 9: what it all took. When each service was made safe, by whom and on what evidence, and the tokens the AI's
 * work cost beside what changing each service by itself would have. The counts are shown as they are: here the rewrite
 * cost more.
 */
final class Took {

    /** A build that served and was replaced, made by a version of the rewrite withdrawn since. */
    record Before(String on, String rewrite) {
    }

    /**
     * @param state    as the governor says it: done, older, off, accepted, and so on
     * @param on       the day it was decided, or null when nothing has been
     * @param until    the day an accepted risk ends, or null
     * @param rewrite  the version of the rewrite its build stands on, or null
     * @param compared how many requests its patched build was compared on
     */
    record Done(String service, String faces, String state, String on, String by, String until, String rewrite,
            int compared, List<Before> before) {
    }

    record Written(String version, String state, int tokens) {
    }

    /**
     * @param open     how many services still run the old library
     * @param accepted how many of those a person has accepted, for now
     * @param clear    services that never contained it
     * @param tokens   what writing every version of the rewrite cost; using one costs nothing
     * @param directly what changing each patched service by itself would have cost
     * @param measured the services that was recorded for; the rest is their average
     * @param faulty   services whose recorded change gets a recorded case wrong
     */
    record Summary(String today, String by, int open, int accepted, List<Done> services, List<String> clear,
            List<Written> rewrites, int tokens, long directly, List<String> measured, List<Trials.Tried> faulty) {
    }

    private final Governor governor;
    private final Services services;
    private final Trials trials;
    private final Patching patching;
    private final WaysOut ways;

    Took(Governor governor, Services services, Trials trials, Patching patching, WaysOut ways) {
        this.governor = governor;
        this.services = services;
        this.trials = trials;
        this.patching = patching;
        this.ways = ways;
    }

    Summary look(String notice) throws IOException {
        Governor.Look look = governor.look(notice);
        List<Trials.Trial> patched = trials.all();
        List<Done> done = new ArrayList<>();
        for (Governor.Line line : look.lines()) {
            done.add(done(line, patched));
        }
        List<String> clear = services.all().stream().map(Services.Service::name)
                .filter(name -> look.lines().stream().noneMatch(line -> line.service().equals(name))).toList();
        List<Written> rewrites = patching.all().stream()
                .map(one -> new Written(one.address().substring(one.address().lastIndexOf('@') + 1), one.state(),
                        one.tokens())).toList();

        var recorded = patching.recorded().directly();
        double average = recorded.values().stream().mapToInt(Integer::intValue).average().orElse(0);
        double directly = 0;
        List<String> measured = new ArrayList<>();
        List<Trials.Tried> faulty = new ArrayList<>();
        for (Trials.Trial trial : patched) {
            Integer tokens = recorded.get(trial.service());
            directly += tokens == null ? average : tokens;
            if (tokens != null) {
                measured.add(trial.service());
                Trials.Tried tried = patching.directly(trial.service());
                if (tried != null && tried.wrong() > 0) {
                    faulty.add(tried);
                }
            }
        }
        return new Summary(look.today(), look.by(), look.open(), look.accepted(), done, clear, rewrites,
                rewrites.stream().mapToInt(Written::tokens).sum(), Math.round(directly), measured, faulty);
    }

    private Done done(Governor.Line line, List<Trials.Trial> patched) throws IOException {
        String name = line.service();
        Trials.Trial trial = patched.stream().filter(one -> one.service().equals(name)).findFirst().orElse(null);
        if (trial != null) {
            List<Trials.Decision> served = trials.decisions().stream()
                    .filter(one -> one.action().equals("took-over") && one.service().equals(name)).toList();
            int replaced = trial.took() ? served.size() - 1 : served.size();
            List<Before> before = served.subList(0, replaced).stream()
                    .map(one -> new Before(one.on(), one.rewrite())).toList();
            Trials.Decision last = trial.took() ? served.get(replaced) : null;
            return new Done(name, line.faces(), line.state(), last == null ? null : last.on(),
                    last == null ? null : last.by(), null, trial.rewrite(), trial.standing().compared(), before);
        }
        WaysOut.Choice chosen = ways.chosen(name).orElse(null);
        return chosen == null ? new Done(name, line.faces(), line.state(), null, null, null, null, 0, List.of())
                : new Done(name, line.faces(), line.state(), chosen.on(), chosen.by(), chosen.until(), null, 0,
                        List.of());
    }
}
