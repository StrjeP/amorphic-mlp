package dev.amorphic.governor;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.approval.InAdvance;
import dev.amorphic.inventory.Json;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The record of decisions: append only, one JSON line each, in order. The app and the governor service write to the
 * same file, so whoever approves, the record is in one place.
 *
 * <p>Each decision is written in the shared shape ({@link dev.amorphic.approval.Decision}), with this governor's own
 * record kept whole in its {@code details}, so it reads back exactly as it was made. Lines written before the shared
 * shape are this governor's own records, and read as they always did. An approval of a whole move is the shared
 * governor's own ({@link InAdvance}), in the same file.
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
            out.add(dev.amorphic.approval.Decision.IN_ADVANCE.equals(d.how()) ? Decision.move(d) : own(d.details()));
        }
        return out;
    }

    /** The whole moves approved in advance, kept in this log. */
    InAdvance inAdvance(Clock clock) {
        return new InAdvance(log, clock, null);
    }

    /** What a person last asked for from this capability, if anything. */
    Optional<Decision> askedFor(String capability) {
        return read().stream().filter(d -> Decision.INSTRUCTION.equals(d.change()))
                .filter(d -> dev.amorphic.addressing.Address.parse(d.wanted()).name().equals(capability))
                .reduce((a, b) -> b);
    }

    /** The latest step made since a whole move was last approved, if there is one. */
    Optional<Decision> lastStep() {
        Decision last = null;
        for (Decision d : read()) {
            if (Decision.IN_ADVANCE.equals(d.how())) {
                last = null;
            } else if (Decision.AS_APPROVED.equals(d.how())) {
                last = d;
            }
        }
        return Optional.ofNullable(last);
    }

    /**
     * One of this governor's records in the shared shape. An approval the governor carried out is {@code made}; one
     * that waits for the app to be redeployed is {@code approved}, and the redeploy that follows is {@code made}, as is
     * each step of a whole move approved in advance; a table applied by hand, or the app deployed by hand, is {@code by-hand}.
     */
    static dev.amorphic.approval.Decision shared(JsonNode node) {
        Decision d = own(node);
        String how = switch (d.how()) {
            case "approved, needs the app redeployed" -> dev.amorphic.approval.Decision.APPROVED;
            case "approved", "redeployed for an approval", Decision.AS_APPROVED -> dev.amorphic.approval.Decision.MADE;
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
