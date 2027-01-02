package dev.amorphic.demo;

import dev.amorphic.addressing.Instance;
import dev.amorphic.expectation.EvalRun;
import dev.amorphic.expectation.EvalRunLog;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/**
 * The record of how each running version did on the test cases it was sent: one JSON line a run, kept across restarts.
 */
final class CaseRuns {

    private final EvalRunLog log;
    private final Instant started;

    /** @param started when this app started: it may be another build than the one that made the earlier runs */
    CaseRuns(Path record, Instant started) {
        this.log = new EvalRunLog(record);
        this.started = started;
    }

    void add(Instant at, EvalRun run) {
        log.append(at, run);
    }

    /** The latest run of each instance over each set of cases, leaving out what ran inside this app before it restarted. */
    List<EvalRunLog.Entry> current() {
        return log.latest().stream().filter(e -> !e.at().isBefore(started)
                || Instance.name(e.run().instance()).qualifier(Instance.HOST).isEmpty()).toList();
    }
}
