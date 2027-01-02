package dev.amorphic.concierge;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.catalogue.Places;
import dev.amorphic.inventory.Binding;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.inventory.HealthCheck;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.InventorySnapshot;
import dev.amorphic.inventory.Whereabouts;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A kitchen with gas and electric ovens. Tests say what is in the book, what is switched on, and who does the baking. */
final class Kitchen {

    static final Instant NOW = Instant.parse("2026-12-23T12:00:00Z");
    static final String GAS = "pkg:kitchen/bake@1.0?oven=gas";
    static final String ELECTRIC = "pkg:kitchen/bake@1.1?oven=electric";
    static final String NEW = "pkg:kitchen/bake@1.2?oven=electric";
    static final String CELLAR = "http://cellar";
    static final String WALL = "http://wall";
    static final String CORNER = "http://corner";

    private final StringBuilder book = new StringBuilder("""
            changes:
              - entry: pkg:definition/version@1.1
                aspects:
                  placement: { schema: pkg:schema/catalogue-placement@1.0 }
                  access: { schema: pkg:schema/catalogue-access@1.0 }
                  contract: { schema: pkg:schema/catalogue-contract@1.0, fixed: true }
                  visibility: { schema: pkg:schema/catalogue-visibility@1.0 }
                  lifecycle: { schema: pkg:schema/catalogue-lifecycle@1.0 }
                  other-ways: { schema: pkg:schema/catalogue-other-ways@1.0 }
              - entry: pkg:kitchen/bake
                about: { kind: capability, description: Bakes. }
            """);
    private final List<InventorySnapshot.Standing> standings = new ArrayList<>();
    private final List<InventorySnapshot.Placement> table = new ArrayList<>();
    private final List<InventorySnapshot.CatalogueEntry> always = new ArrayList<>();
    private final Set<String> served = new HashSet<>();
    private final List<InventorySnapshot.Declared> declared = new ArrayList<>();
    private final List<Whereabouts.Thing> things = new ArrayList<>();
    private final Path record;
    private final List<InventorySnapshot.Shown> shown = new ArrayList<>();
    boolean closed;

    Kitchen(Path record) {
        this.record = record;
    }

    /** Writes a version in the book. {@code more} is anything else its entry says, as YAML. */
    Kitchen knows(String version, String more) {
        book.append("  - entry: ").append(version).append("\n    placement: { locations: [remote, local] }\n");
        if (more != null) {
            book.append("    ").append(more).append("\n");
        }
        return this;
    }

    Kitchen knows(String version) {
        return knows(version, null);
    }

    Kitchen stands(String version, String where, Binding.State state, String why) {
        standings.add(new InventorySnapshot.Standing(version, where, state, NOW, ovenAt(where), why,
                List.of(), state == Binding.State.CONFIRMED));
        return this;
    }

    Kitchen runs(String version, String where) {
        return stands(version, where, Binding.State.CONFIRMED, "it answers as itself");
    }

    /** What answers there calls itself {@code instance}, whatever anybody else calls it. */
    Kitchen runsAs(String version, String where, String instance) {
        standings.add(new InventorySnapshot.Standing(version, where, Binding.State.CONFIRMED, NOW, instance, "it answers as itself",
                List.of(), true));
        return this;
    }

    /** A line of the table. {@code where} is null inside the program. */
    Kitchen table(String role, String version, String where) {
        table.add(new InventorySnapshot.Placement("bake", role, version, where == null ? "local" : "remote", where, null,
                new HealthCheck(HealthCheck.Status.UP, where, 1L, "200")));
        return this;
    }

    /** Says that the instance that answers at {@code where} is meant to be there. */
    Kitchen declares(String version, String where) {
        declared.add(new InventorySnapshot.Declared("pkg:instance/" + ovenAt(where), version, where));
        return this;
    }

    static String ovenAt(String where) {
        return "oven-at-" + where.substring(7).replace("/", "");
    }

    /** Anything else the book says, as YAML: a place, or a kind of one. */
    Kitchen says(String entries) {
        book.append(entries.indent(2));
        return this;
    }

    /** A platform says that the instance of this name is in these places, and so in all that they are inside. */
    Kitchen isIn(String instance, String... places) {
        return isIn(Whereabouts.State.THERE, true, instance, places);
    }

    Kitchen isIn(Whereabouts.State state, boolean running, String instance, String... places) {
        Places known = known().places();
        Set<String> all = new java.util.LinkedHashSet<>();
        for (String p : places) {
            all.add(p);
            known.around(Address.parse(p)).forEach(o -> all.add(o.toString()));
        }
        things.add(new Whereabouts.Thing("head-office", instance, "id-" + things.size(), "pkg:instance/" + instance, null, null,
                state, NOW, running, null, List.copyOf(all), null));
        return this;
    }

    private CatalogueCopy known() {
        return CatalogueLog.parse(book.toString(), Path.of("."), "the kitchen's").fold(Address.parse("pkg:catalogue/kitchen"));
    }

    /** The oven at {@code where} gets every test case of {@code spec} right. */
    Kitchen meets(String version, String where, String spec) {
        shown.add(new InventorySnapshot.Shown("pkg:instance/" + ovenAt(where), version, spec, "pkg:evals/bake@1.0", NOW, 3,
                List.of()));
        return this;
    }

    Kitchen alwaysInside(String version) {
        always.add(new InventorySnapshot.CatalogueEntry("bake", "capability", version, List.of("local"), null, null,
                List.of(), "inside the program (always)"));
        return this;
    }

    Kitchen hasServed(String version, String where) {
        served.add(version + " at " + where);
        return this;
    }

    /** Whose what was made is. Everybody may use it, unless a test says otherwise. */
    Sharing sharing = Sharing.withEverybody();

    Concierge concierge() {
        CatalogueCopy known = known();
        InventorySnapshot seen = new InventorySnapshot(NOW, 1, "kitchen.yaml", true, List.of(), 0, table,
                new EvidenceView(1, List.of(), List.of()), always, List.of(), null, standings,
                declared, things.isEmpty() ? null : new Whereabouts(List.of(), things, List.of(), List.of()), shown);
        Inventory inventory = timeout -> closed ? new Inventory.Unavailable("nobody is in") : new Inventory.Observed(seen);
        return new Concierge(known::catalogue, known::places, known::recipesOfParts, inventory, (version, where) -> served.contains(version + " at " + where), record,
                Clock.fixed(NOW, ZoneOffset.UTC), sharing);
    }

    Answer ask(String wanted, String caller) {
        return concierge().ask(new Request(Address.parse(wanted), caller), Duration.ofSeconds(3));
    }

    /** Asked by somebody who says how they will ask: over REST, or with an envelope. */
    Answer askedWith(String speaks, String wanted) {
        return concierge().ask(new Request(Address.parse(wanted), null, speaks), Duration.ofSeconds(3));
    }

    /** Asked by somebody who says where they are, or where it has to be. Either may be null. */
    Answer askedFrom(String near, String only, String wanted) {
        return concierge().ask(new Request(Address.parse(wanted), null, null, near == null ? null : Address.parse(near),
                only == null ? null : Address.parse(only)), Duration.ofSeconds(3));
    }

    Answer ask(String wanted) {
        return ask(wanted, null);
    }
}
