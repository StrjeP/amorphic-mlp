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
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.HttpHealthProbe;
import dev.amorphic.inventory.HttpMetaProbe;
import dev.amorphic.inventory.Instances;
import dev.amorphic.inventory.ObservedInventory;
import dev.amorphic.inventory.PlatformReport;
import dev.amorphic.inventory.Platforms;
import dev.amorphic.inventory.RoutingView;
import dev.amorphic.inventory.Sources;
import dev.amorphic.inventory.Whereabouts;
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
    static final Address REST_LAYER_2 = Address.parse("pkg:kitchen/rest-layer@1.1?lang=java");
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

    /** A fault was corrected in the front, and so there is a new version of the recipe too. */
    static final String CORRECTED_LAYER = """
              - entry: pkg:kitchen/rest-layer@1.1?lang=java
                placement: { locations: [local] }
            """;
    static final String CORRECTED = CORRECTED_LAYER + FRONT.substring(FRONT.indexOf("  - entry: pkg:recipe/over-rest@1.0"))
            .replace("over-rest@1.0", "over-rest@1.1").replace("rest-layer@1.0", "rest-layer@1.1");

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
    private final List<RoutingView.Role> table = new ArrayList<>();
    /** What the platforms say is running, and where. */
    private final List<PlatformReport> reports = new ArrayList<>();
    /** It follows whatever is started, by asking it who it is. */
    final ObservedInventory inventory;
    /** What the layer does to the module's answers. A good one does nothing. */
    UnaryOperator<Handler> layer = UnaryOperator.identity();
    int tests;
    /** What day it is. */
    Clock clock = CLOCK;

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
        this.inventory = new ObservedInventory(() -> new RoutingView(1, "kitchen.yaml", table),
                () -> new EvidenceView(1, List.of(), List.of()), new HttpHealthProbe(), new HttpMetaProbe(),
                () -> new CatalogueView(now().catalogue(), null, Map.of(), now().places(), now().recipesOfParts()),
                () -> Instances.NONE, 0, CLOCK, Map.of(), dir.resolve("bindings.jsonl"),
                new Platforms(() -> new Sources.Reports(List.copyOf(reports), List.of()), dir.resolve("platforms.jsonl"), Whereabouts.FRESH));
    }

    /** Two floors of the restaurant, which are places. */
    static final String FLOORS = """
              - entry: pkg:place.region/cellar
                about: { description: Downstairs. }
              - entry: pkg:place.region/attic
                about: { description: Upstairs. }
              - entry: pkg:place.computer/till
                about: { description: The computer beside the wine. }
                inside: { places: [pkg:place.region/cellar] }
            """;

    /** A platform says that {@code instance} runs on the till, which is in the cellar. */
    void isOnTheTill(String instance) {
        reports.add(new PlatformReport(PlatformReport.SCHEMA, "head-office", CLOCK.instant(), "pkg:place.computer/till", "the-till",
                Map.of(), List.of(), List.of(), List.of(new PlatformReport.Found("larder", "id-1", instance,
                        new PlatformReport.Image(List.of("sha256:d4a"), null), List.of(), true, Map.of()))));
    }

    /** One with the larder and the recipe. */
    static Kitchen usual(Path dir) throws IOException {
        return new Kitchen(dir, larder("1.0"), FRONT);
    }

    Kitchen serves(Address version) {
        table.clear();
        table.add(new RoutingView.Role("larder", "serve", version.toString(), "local", null, null));
        return this;
    }

    /** It runs inside the program too, and nobody is sent to it yet. */
    void tries(Address version) {
        table.add(new RoutingView.Role("larder", "shadow", version.toString(), "local", null, null));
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
        FrontTests.Layer rest = setup -> RestFront.start(layer.apply(setup.handler()), setup.form(), setup.path(),
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
        FrontTests front = new FrontTests(Map.of(REST_LAYER, rest, REST_LAYER_2, rest),
                version -> Kitchen.class.getClassLoader(),
                schema -> catalogue.schema(schema).chosen().orElseThrow().text());
        return making(recipe -> {
            tests++;
            return front.run(recipe);
        });
    }

    Making making(Tests tests) {
        Concierge concierge = new Concierge(() -> now().catalogue(), () -> now().places(), () -> now().recipesOfParts(),
                inventory, (version, where) -> false, dir.resolve("asked.jsonl"), clock, new Shares(dir, clock));
        return new Making(concierge, catalogue, tests, decisions, dir.resolve("wanted.jsonl"), new Shares(dir, clock), clock);
    }

    /** What can be run on this computer: both versions of the front, and the larder. All of it is in this test's own files. */
    static final List<Path> FILES = java.util.Arrays.stream(System.getProperty("java.class.path").split(java.io.File.pathSeparator))
            .map(Path::of).toList();
    static final Running.Program PROGRAM = new Running.Program(FILES, "dev.amorphic.front.Serve");

    Running running() {
        return running(Map.of(REST_LAYER, PROGRAM, REST_LAYER_2, PROGRAM));
    }

    Running running(Map<Address, Running.Program> fronts) {
        return new Running(making(), catalogue, inventory, fronts, version -> version.name().equals("larder") ? FILES : List.of(),
                dir, clock);
    }

    Owners owners() {
        return new Owners(making(), catalogue, decisions, dir, clock);
    }

    /** The chef's team asks to share it, and the head waiter's agrees. */
    void shared(Made made) {
        owners().share(Address.parse(made.instance()), "Carl", "chef", "to plan the menus");
        if (!(owners().approve("share-" + Address.parse(made.instance()).name() + "-with-chef", "Ana", made.owner())
                instanceof dev.amorphic.approval.Approvals.Answer.Complete)) {
            throw new IllegalStateException(made.instance() + " isn't shared");
        }
    }

    /** The stock list that the head waiter's larder works from, which isn't the sample that it is tested with. */
    Map<String, String> stock() throws IOException {
        Path stock = dir.resolve("todays-stock.json");
        Files.writeString(stock, "{ \"top\": [\"honey\"] }");
        return Map.of("stock", stock.toString());
    }

    /** Asks for it, and has both people agree. */
    void approved() {
        Reply.Proposed p = (Reply.Proposed) asks(Accept.NEW);
        agreed(p.proposal().id());
    }

    void agreed(String id) {
        making().approve(id, "Ana", "head-waiter");
        if (!(making().approve(id, "Kim", "larder-team") instanceof dev.amorphic.approval.Approvals.Answer.Complete)) {
            throw new IllegalStateException(id + " isn't approved");
        }
    }

    /** Nothing a test started is left running. */
    void close() {
        Shares shares = new Shares(dir, clock);
        running().all().forEach(m -> shares.users(m).forEach(u -> owners().giveUp(Address.parse(m.instance()), "Carl", u, "the test is over",
                null)));
        running().all().forEach(m -> running().stop(Address.parse(m.instance()), "Whoever tidies up", m.owner(), "the test is over"));
        inventory.close();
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
