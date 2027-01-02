package dev.amorphic.concierge;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.Places;
import dev.amorphic.catalogue.RecipesOfParts;
import dev.amorphic.inventory.Inventory;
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
    private final Supplier<Places> places;
    private final Supplier<RecipesOfParts> recipes;
    private final Inventory inventory;
    private final History history;
    private final Path record;
    private final Sharing sharing;
    private final Clock clock;

    /** One that can't tell where anything is, since nobody has described any places to it. */
    public Concierge(Supplier<Catalogue> catalogue, Inventory inventory, History history, Path record, Clock clock) {
        this(catalogue, Places::none, inventory, history, record, clock);
    }

    /**
     * @param places the places in the catalogue, which say what is inside what
     * @param record the file every answer is kept in, one line each
     */
    public Concierge(Supplier<Catalogue> catalogue, Supplier<Places> places, Inventory inventory, History history,
            Path record, Clock clock) {
        this(catalogue, places, RecipesOfParts::none, inventory, history, record, clock);
    }

    /**
     * @param recipes the recipes in the catalogue, which say what could be made for a caller that nothing running suits
     */
    public Concierge(Supplier<Catalogue> catalogue, Supplier<Places> places, Supplier<RecipesOfParts> recipes,
            Inventory inventory, History history, Path record, Clock clock) {
        this(catalogue, places, recipes, inventory, history, record, clock, Sharing.withEverybody());
    }

    /** @param sharing whose each thing is that was made from a recipe, and who else may use it */
    public Concierge(Supplier<Catalogue> catalogue, Supplier<Places> places, Supplier<RecipesOfParts> recipes,
            Inventory inventory, History history, Path record, Clock clock, Sharing sharing) {
        this.catalogue = Objects.requireNonNull(catalogue);
        this.places = Objects.requireNonNull(places);
        this.recipes = Objects.requireNonNull(recipes);
        this.inventory = Objects.requireNonNull(inventory);
        this.history = Objects.requireNonNull(history);
        this.record = Objects.requireNonNull(record);
        this.clock = Objects.requireNonNull(clock);
        this.sharing = Objects.requireNonNull(sharing);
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

    /** The same answer with nothing recorded, for the system's own use: nobody is being sent anywhere. */
    public Answer look(Request request, Duration timeout) {
        return answer(request, timeout);
    }

    /** Every answer given so far, oldest first. */
    public List<Asked> asked() {
        return new JsonLines<>(record, Asked.class).all();
    }

    private Answer answer(Request request, Duration timeout) {
        Catalogue known;
        Places described;
        RecipesOfParts written;
        try {
            known = catalogue.get();
            described = places.get();
            written = recipes.get();
        } catch (RuntimeException e) {
            return new Answer.CannotTell(request, "the catalogue can't be read: " + e.getMessage(), List.of());
        }
        return switch (inventory.observe(timeout)) {
            case Inventory.Observed o -> new Choice(request, known.knowing(o.snapshot().met()), described, written, o.snapshot(), history, sharing).make();
            case Inventory.Unavailable u -> new Answer.CannotTell(request,
                    "the inventory can't say what is running: " + u.reason(), List.of());
        };
    }

    private static Answer warned(Answer answer, String warning) {
        List<String> all = java.util.stream.Stream.concat(answer.warnings().stream(), java.util.stream.Stream.of(warning))
                .toList();
        return switch (answer) {
            case Answer.Directions d -> new Answer.Directions(d.request(), d.version(), d.instance(), d.where(),
                    d.access(), d.ways(), d.through(), d.why(), d.others(), d.lookedAt(), all);
            case Answer.NoMatch n -> new Answer.NoMatch(n.request(), n.why(), n.others(), n.couldBe(), n.lookedAt(),
                    all);
            case Answer.CannotTell c -> new Answer.CannotTell(c.request(), c.why(), all);
        };
    }
}
