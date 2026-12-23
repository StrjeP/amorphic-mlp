package dev.amorphic.governor;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.inventory.Json;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The record of decisions: append only, one JSON line each, in order. The app and the governor service write to the
 * same file, so whoever approves, the record is in one place.
 *
 * <p>Each decision is written in the shared shape ({@link dev.amorphic.approval.Decision}), with this governor's own
 * record kept whole in its {@code details}, so it reads back exactly as it was made. Lines written before the shared
 * shape are this governor's own records, and read as they always did.
 */
public final class DecisionLog {

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = Json.MAPPER;

    private final FileDecisions log;

    public DecisionLog(Path file) {
        this.log = new FileDecisions(file, DecisionLog::shared);
    }

    public synchronized void record(Decision d) {
        log.add(shared(JSON.valueToTree(d)));
    }

    public List<Decision> read() {
        List<Decision> out = new ArrayList<>();
        for (dev.amorphic.approval.Decision d : log.all()) {
            out.add(own(d.details()));
        }
        return out;
    }

    /**
     * One of this governor's records in the shared shape. An approval the governor carried out is {@code made}; one
     * that waits for the app to be redeployed is {@code approved}, and the redeploy that follows is {@code made}; a
     * table applied by hand, or the app deployed by hand, is {@code by-hand}.
     */
    static dev.amorphic.approval.Decision shared(JsonNode node) {
        Decision d = own(node);
        String how = switch (d.how()) {
            case "approved, needs the app redeployed" -> dev.amorphic.approval.Decision.APPROVED;
            case "approved", "redeployed for an approval" -> dev.amorphic.approval.Decision.MADE;
            default -> dev.amorphic.approval.Decision.BY_HAND;
        };
        List<String> changes = new ArrayList<>();
        if (d.generation() != null) {
            changes.add("table generation " + d.generation());
        }
        if (d.catalogue() != null) {
            changes.add(d.catalogue() + " change " + d.catalogueChangeNumber());
        }
        if (d.deploy() != null) {
            changes.add("deploy " + d.deploy());
        }
        return new dev.amorphic.approval.Decision(dev.amorphic.approval.Decision.SCHEMA, d.at(), null, d.by(), null, how,
                d.proposal(), d.rule() != null ? d.rule() : d.change(), null, d.why(),
                d.evidence() == null ? List.of() : List.of(d.evidence()), changes, JSON.valueToTree(d), null);
    }

    private static Decision own(JsonNode node) {
        try {
            return JSON.treeToValue(node, Decision.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("cannot read a decision: " + e.getOriginalMessage(), e);
        }
    }
}
