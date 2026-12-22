package dev.amorphic.forced;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.approval.Decision;
import dev.amorphic.approval.Decisions;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.records.JsonLines;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * The demo's one decision log, kept through the shared governor ({@code :approval}): what was done about each
 * service's builds, and the ways out a person chose, each in the shared shape with this demo's own record whole in its
 * details, so it reads back exactly. Lines written before are read as they were: the builds' decisions in the same
 * file, and the choices in {@code ways.jsonl}, which is no longer written.
 */
final class DecisionLog {

    static final String FILE = "decisions.jsonl";
    /** What the ways out chosen were kept in, before they joined the one log. Read, never written. */
    static final String WAYS_BEFORE = "ways.jsonl";

    /** The kinds of decision about a service's builds. */
    static final Set<String> BUILDS = Set.of("patched", "unchanged", "took-over", "caught");
    /** The kinds of decision about a way out. */
    static final Set<String> WAYS = Set.of("older", "off", "accept");

    private DecisionLog() {}

    static Decisions open(Path records) {
        return new FileDecisions(records.resolve(FILE), DecisionLog::older);
    }

    /** Lines kept in a file that is no longer written, or none if there is no such file. */
    static <T> List<T> before(Path records, String file, Class<T> type) {
        Path path = records.resolve(file);
        return Files.exists(path) ? new JsonLines<>(path, type).all() : List.of();
    }

    static JsonNode details(Object record) {
        return FileDecisions.json().valueToTree(record);
    }

    /** This demo's own record of each decision of {@code kinds}, oldest first. */
    static <T> List<T> own(Decisions log, Set<String> kinds, Class<T> type) {
        return log.all().stream().filter(d -> kinds.contains(d.kind())).map(d -> {
            try {
                return FileDecisions.json().treeToValue(d.details(), type);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("can't read a decision of " + d.kind() + ": " + e.getOriginalMessage(), e);
            }
        }).toList();
    }

    /**
     * A decision about builds written before the shared shape, in it: a build was patched by hand; taking over was the
     * governor's proposal, made; a catch turned it down.
     */
    static Decision older(JsonNode line) {
        Trials.Decision d;
        try {
            d = FileDecisions.json().treeToValue(line, Trials.Decision.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("can't read a decision written before " + Decision.SCHEMA + ": "
                    + e.getOriginalMessage(), e);
        }
        String how = switch (d.action()) {
            case "took-over" -> Decision.MADE;
            case "caught" -> Decision.DECLINED;
            default -> Decision.BY_HAND;
        };
        return new Decision(Decision.SCHEMA, null, d.on(), d.by() == null || d.by().isEmpty() ? null : d.by(), null, how,
                how.equals(Decision.BY_HAND) ? null : Trials.takeOver(d.service()), d.action(), null, null, List.of(),
                List.of(), line, null);
    }
}
