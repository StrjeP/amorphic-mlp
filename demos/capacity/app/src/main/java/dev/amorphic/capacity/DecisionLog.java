package dev.amorphic.capacity;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Decision;
import dev.amorphic.approval.Decisions;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.records.JsonLines;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * The demo's one decision log, kept through the shared governor ({@code :approval}): every decision about room on the
 * disk, about the customers' program and about approvals in advance, each in the shared shape with this demo's own
 * record whole in its details, so it reads back exactly. Lines written before are read as they were: the room
 * decisions in the same file, and the two files that are no longer written, {@code program-decisions.jsonl} and
 * {@code standing.jsonl}.
 */
final class DecisionLog {

    static final String FILE = "decisions.jsonl";
    /** What the program decisions were kept in, before they joined the one log. Read, never written. */
    static final String PROGRAMS_BEFORE = "program-decisions.jsonl";
    /** What the approvals in advance were kept in, before they joined the one log. Read, never written. */
    static final String STANDING_BEFORE = "standing.jsonl";

    /** The kinds of decision about room on the disk. */
    static final Set<String> ROOM = Set.of(Proposals.DELETE, Proposals.MOVE, Proposals.UNDO, Proposals.BUY, Proposals.ANSWER);

    private DecisionLog() {}

    /** Whether {@code d} is about room on the disk: an approval in advance is about the same kinds, and isn't one. */
    static boolean room(Decision d) {
        return ROOM.contains(d.kind()) && !Decision.IN_ADVANCE.equals(d.how());
    }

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

    static <T> T own(Decision d, Class<T> type) {
        try {
            return FileDecisions.json().treeToValue(d.details(), type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("can't read the decision about " + d.proposal() + ": " + e.getOriginalMessage(), e);
        }
    }

    /** A decision about room written before the shared shape, in it: an undo was nobody's proposal, the rest were made. */
    static Decision older(JsonNode line) {
        Proposals.Decision d;
        try {
            d = FileDecisions.json().treeToValue(line, Proposals.Decision.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("can't read a decision written before " + Decision.SCHEMA + ": "
                    + e.getOriginalMessage(), e);
        }
        return new Decision(Decision.SCHEMA, null, d.after().toString(), d.by(), d.as(),
                d.action().equals(Proposals.UNDO) ? Decision.BY_HAND : Decision.MADE, d.proposal(), d.action(),
                Address.parse(d.dataset()), null, List.of(), List.of(), line, null);
    }
}
