package dev.amorphic.making;

import dev.amorphic.access.Handler;
import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Decisions;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.concierge.Accept;
import dev.amorphic.concierge.Concierge;
import dev.amorphic.concierge.Request;
import dev.amorphic.front.RestFront;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.inventory.HealthCheck;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.InventorySnapshot;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/** A restaurant whose larder can only be asked from inside the program that plans the menus. */
final class Kitchen {

    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-24T18:00:00Z"), ZoneOffset.UTC);
    static final String LARDER = "pkg:kitchen/larder";
    static final Address LARDER_1 = Address.parse("pkg:kitchen/larder@1.0?lang=java");
    static final Address REST_LAYER = Address.parse("pkg:kitchen/rest-layer@1.0?lang=java");
    static final Address OVER_REST = Address.parse("pkg:recipe/over-rest@1.0");
    static final Address LARDER_OVER_REST = Address.parse("pkg:recipe/larder-over-rest@1.0");
    static final String PROPOSED = "larder-over-rest-1.0";

    static final String BOOK = """
            changes:
              - entry: pkg:schema/owner@1.0
                content: { file: any.json }
              - entry: pkg:schema/larder-request@1.0
                content: { file: larder-request.json }
              - entry: pkg:definition/version@1.1
                aspects:
                  placement: { schema: pkg:schema/catalogue-placement@1.0 }
                  access: { schema: pkg:schema/catalogue-access@1.0 }
                  contract: { schema: pkg:schema/catalogue-contract@1.0, fixed: true }
                  visibility: { schema: pkg:schema/catalogue-visibility@1.0 }
                  lifecycle: { schema: pkg:schema/catalogue-lifecycle@1.0 }
                  module: { schema: pkg:schema/catalogue-module@1.0, fixed: true }
                  owner: { schema: pkg:schema/owner@1.0 }
              - entry: pkg:kitchen/larder
                about: { kind: capability, description: Knows what is on the shelves. }
            """;
    static final String FRONT = """
              - entry: pkg:kitchen/rest-layer
                about: { kind: tooling, description: Answers over REST for a module. }
              - entry: pkg:kitchen/rest-layer@1.0?lang=java
                placement: { locations: [local] }
              - entry: pkg:recipe/over-rest@1.0
                about: { description: Puts a REST layer in front of a Java module., owner: platform-team }
                needs:
                  parts:
                    rest-layer: { is: "pkg:kitchen/rest-layer@1.0?lang=java" }
                    module: { any: { lang: java } }
                  room: { memory: 64 MB, processors: 0.25 }
                front: { part: rest-layer, for: module, asked: rest }
                template: { name: pkg:template/container-service }
            """;

    static String larder(String version) {
        return """
              - entry: pkg:kitchen/larder@%s?lang=java
                placement: { locations: [local] }
                owner: { name: larder-team }
                contract: { request: pkg:schema/larder-request@1.0, ensures: { shelves: pkg:schema/shelves@1.0 is held } }
                module:
                  starts: dev.amorphic.making.larder.Larder
                  settings: { stock: The path of the stock list. }
                  room: { memory: 64 MB, processors: 0.1 }
            """.formatted(version);
    }

    final Path dir;
    final FileCatalogue catalogue;
    final Decisions decisions;
    /** What inside the program serves now. */
    private final List<InventorySnapshot.Placement> table = new ArrayList<>();
    /** What the layer does to the module's answers. A good one does nothing. */
    UnaryOperator<Handler> layer = UnaryOperator.identity();
    int tests;

    Kitchen(Path dir, String... entries) throws IOException {
        this.dir = dir;
        Files.writeString(dir.resolve("any.json"), "{ \"type\": \"object\" }");
        Files.writeString(dir.resolve("larder-request.json"),
                "{ \"type\": \"object\", \"properties\": { \"shelf\": { \"type\": \"string\" } } }");
        Files.writeString(dir.resolve("catalogue.yaml"), BOOK + String.join("", entries));
        this.catalogue = new FileCatalogue(dir.resolve("catalogue.yaml"), Address.parse("pkg:catalogue/kitchen"), CLOCK,
                Runnable::run).writers(Set.of("governor"));
        this.decisions = new FileDecisions(dir.resolve("decisions.jsonl"));
        serves(LARDER_1);
    }

    /** One with the larder and the recipe. */
    static Kitchen usual(Path dir) throws IOException {
        return new Kitchen(dir, larder("1.0"), FRONT);
    }

    Kitchen serves(Address version) {
        table.clear();
        table.add(new InventorySnapshot.Placement("larder", "serve", version.toString(), "local", null, null,
                new HealthCheck(HealthCheck.Status.UP, null, 1L, "inside")));
        return this;
    }

    /** Adds to the end of the catalogue by hand. */
    void write(String entries) throws IOException {
        Files.writeString(dir.resolve("catalogue.yaml"), entries, java.nio.file.StandardOpenOption.APPEND);
        if (!catalogue.check()) {
            throw new IllegalStateException(String.valueOf(catalogue.health().problem()));
        }
    }

    /** Reads its records afresh each time, as a program that was restarted would. */
    Making making() {
        FrontTests front = new FrontTests(Map.of(REST_LAYER, (module, form) -> RestFront.start(layer.apply(module), form,
                "/larder", new InetSocketAddress(InetAddress.getLoopbackAddress(), 0))),
                version -> Kitchen.class.getClassLoader(),
                schema -> catalogue.schema(schema).chosen().orElseThrow().text());
        return making(recipe -> {
            tests++;
            return front.run(recipe);
        });
    }

    Making making(Tests tests) {
        InventorySnapshot seen = new InventorySnapshot(CLOCK.instant(), 1, "kitchen.yaml", true, List.of(), 0, List.copyOf(table),
                new EvidenceView(1, List.of(), List.of()), List.of(), List.of(), null, List.of(), List.of(), null);
        Concierge concierge = new Concierge(() -> now().catalogue(), () -> now().places(), () -> now().recipesOfParts(),
                timeout -> new Inventory.Observed(seen), (version, where) -> false, dir.resolve("asked.jsonl"), CLOCK);
        return new Making(concierge, catalogue, tests, decisions, dir.resolve("wanted.jsonl"), CLOCK);
    }

    CatalogueCopy now() {
        return catalogue.listing();
    }

    static Request over(String speaks, String caller, Accept accept) {
        return new Request(Address.parse(LARDER), caller, speaks).accepting(accept);
    }

    /** The head waiter asks for the larder over REST. */
    Reply asks(Accept accept) {
        return making().ask(over("rest", "head-waiter", accept), Duration.ofSeconds(3));
    }
}
