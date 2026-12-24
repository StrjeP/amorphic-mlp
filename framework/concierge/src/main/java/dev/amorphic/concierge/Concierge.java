package dev.amorphic.concierge;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.InventorySnapshot;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * A caller says what it needs, and is told which running version to use, where it is and why (spec 07). It puts together
 * what the catalogue knows and what the inventory sees, for one caller. It doesn't make the call, and changes nothing.
 */
public final class Concierge {

    private final Supplier<Catalogue> catalogue;
    private final Inventory inventory;
    private final History history;
    private final Path record;
    private final Clock clock;

    /** @param record the file every answer is kept in, one line each */
    public Concierge(Supplier<Catalogue> catalogue, Inventory inventory, History history, Path record, Clock clock) {
        this.catalogue = Objects.requireNonNull(catalogue);
        this.inventory = Objects.requireNonNull(inventory);
        this.history = Objects.requireNonNull(history);
        this.record = Objects.requireNonNull(record);
        this.clock = Objects.requireNonNull(clock);
    }

    /** Looks at what is running now, and answers. An answer that can't be recorded is still given, with a warning. */
    public Answer ask(Request request, Duration timeout) {
        Answer answer = answer(request, timeout);
        try {
            JsonLines.append(record, Asked.of(answer, clock.instant()));
            return answer;
        } catch (RuntimeException e) {
            return warned(answer, "this answer couldn't be recorded: " + e.getMessage());
        }
    }

    /** Every answer given so far, oldest first. */
    public List<Asked> asked() {
        return new JsonLines<>(record, Asked.class).all();
    }

    private Answer answer(Request request, Duration timeout) {
        Catalogue known;
        try {
            known = catalogue.get();
        } catch (RuntimeException e) {
            return new Answer.CannotTell(request, "the catalogue can't be read: " + e.getMessage(), List.of());
        }
        return switch (inventory.observe(timeout)) {
            case Inventory.Observed o -> choose(request, known, o.snapshot());
            case Inventory.Unavailable u -> new Answer.CannotTell(request,
                    "the inventory can't say what is running: " + u.reason(), List.of());
        };
    }

    private Answer choose(Request request, Catalogue known, InventorySnapshot running) {
        return new Choice(request, known, running, history).make();
    }

    private static Answer warned(Answer answer, String warning) {
        List<String> all = java.util.stream.Stream.concat(answer.warnings().stream(), java.util.stream.Stream.of(warning))
                .toList();
        return switch (answer) {
            case Answer.Directions d -> new Answer.Directions(d.request(), d.version(), d.instance(), d.where(),
                    d.access(), d.ways(), d.why(), d.others(), d.lookedAt(), all);
            case Answer.NoMatch n -> new Answer.NoMatch(n.request(), n.why(), n.others(), n.couldBe(), n.lookedAt(),
                    all);
            case Answer.CannotTell c -> new Answer.CannotTell(c.request(), c.why(), all);
        };
    }
}
