package dev.amorphic.making;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.concierge.Concierge;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.RemoteInventory;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.StreamSupport;

/** The command for whoever asked for something: {@code help} says what it can do. */
public final class Main {

    static final String HELP = """
            Starts what was approved for you, on this computer, and stops it.

              list                                  what was started here, and what is newer than it was made from
              start <recipe> --by <name> --as <who asked> [--settings <file>] [--port <number>]
                                                    start one, and stop what it takes the place of
              stop <instance> --by <name> --as <who asked> --why <reason>

            <recipe> is one that was approved, such as pkg:recipe/larder-over-rest@1.0.
            --settings is a file with what the module has to be given, such as  stock: /home/larder/stock.json
            --where <file> says where everything is. Without it, making.yaml.

            It starts only what was approved, and only for whoever asked for it. It never proposes or approves anything.""";

    private static final Map<String, Set<String>> OPTIONS = Map.of("list", Set.of("where"),
            "start", Set.of("by", "as", "settings", "port", "where"), "stop", Set.of("by", "as", "why", "where"));
    private static final Duration LOOK = Duration.ofSeconds(5);

    private final Function<String, Inventory> inventories;
    private final Clock clock;
    private final PrintStream out;

    Main(Function<String, Inventory> inventories, Clock clock, PrintStream out) {
        this.inventories = inventories;
        this.clock = clock;
        this.out = out;
    }

    public static void main(String[] args) {
        System.exit(new Main(RemoteInventory::new, Clock.systemUTC(), System.out).run(args));
    }

    /** @return 0 if it was done, 1 if it couldn't be, and 2 if it wasn't asked for properly */
    int run(String... args) {
        if (args.length == 0 || Set.of("help", "--help", "-h").contains(args[0])) {
            out.println(HELP);
            return 0;
        }
        try {
            if (!OPTIONS.containsKey(args[0])) {
                throw new IllegalArgumentException("there is no command called '" + args[0] + "'");
            }
            boolean list = args[0].equals("list");
            if (!list && (args.length < 2 || args[1].startsWith("--"))) {
                throw new IllegalArgumentException("say what to " + args[0]);
            }
            Map<String, String> options = options(args, list ? 1 : 2);
            if (list) {
                return list(running(options));
            }
            String by = needed(options, "by");
            String as = needed(options, "as");
            Running.Outcome outcome = args[0].equals("start")
                    ? running(options).start(Address.parse(args[1]), by, as, settings(options.get("settings")), port(options.get("port")))
                    : running(options).stop(Instance.name(args[1]), by, as, needed(options, "why"));
            out.println(Listing.of(outcome));
            return outcome instanceof Running.Refused ? 1 : 0;
        } catch (IllegalArgumentException e) {
            out.println(e.getMessage() + "\nTry: help");
            return 2;
        } catch (RuntimeException e) {
            // Something it needs can't be read or written, so nothing can be said to have been approved.
            out.println(e.getMessage());
            return 1;
        }
    }

    private int list(Running running) {
        List<Made> all = running.all();
        if (all.isEmpty()) {
            out.println("nothing was started here, or it was all stopped");
            return 0;
        }
        Map<Made, Running.OutOfDate> old = new HashMap<>();
        running.outOfDate(LOOK).forEach(o -> old.put(o.made(), o));
        all.forEach(m -> out.println(old.containsKey(m) ? Listing.of(old.get(m))
                : Listing.of(m) + (running.isThere(m) ? "" : "\n    it has stopped by itself")));
        return 0;
    }

    /** What the settings file says: where the catalogue, the inventory, the records and the builds are. */
    private Running running(Map<String, String> options) {
        Path file = Path.of(options.getOrDefault("where", "making.yaml")).toAbsolutePath();
        JsonNode said = yaml(file);
        for (String name : List.of("catalogue", "address", "inventory", "records", "runs")) {
            if (!said.has(name)) {
                throw new IllegalArgumentException(file + " doesn't say its " + name);
            }
        }
        Path beside = file.getParent();
        Path records = beside.resolve(said.get("records").asText());
        Map<Address, List<Path>> builds = new LinkedHashMap<>();
        Map<Address, Running.Program> fronts = new LinkedHashMap<>();
        said.get("runs").properties().forEach(r -> {
            Address version = Address.parse(r.getKey());
            List<Path> files = StreamSupport.stream(r.getValue().path("files").spliterator(), false)
                    .map(f -> beside.resolve(f.asText())).toList();
            builds.put(version, files);
            if (r.getValue().has("main")) {
                fronts.put(version, new Running.Program(files, r.getValue().get("main").asText()));
            }
        });
        FileCatalogue catalogue = new FileCatalogue(beside.resolve(said.get("catalogue").asText()),
                Address.parse(said.get("address").asText()), clock, Runnable::run);
        Inventory inventory = inventories.apply(said.get("inventory").asText());
        Concierge concierge = new Concierge(() -> catalogue.listing().catalogue(), () -> catalogue.listing().places(),
                () -> catalogue.listing().recipesOfParts(), inventory, (version, where) -> false, records.resolve("asked.jsonl"), clock);
        Making making = new Making(concierge, catalogue, recipe -> Tests.Tested.failed("this command tests nothing"),
                new FileDecisions(records.resolve("decisions.jsonl")), records.resolve("wanted.jsonl"), clock);
        return new Running(making, catalogue, inventory, fronts, v -> builds.getOrDefault(v, List.of()), records, clock);
    }

    private static Map<String, String> settings(String file) {
        Map<String, String> settings = new LinkedHashMap<>();
        if (file != null) {
            yaml(Path.of(file)).properties().forEach(s -> {
                if (!s.getValue().isValueNode()) {
                    throw new IllegalArgumentException(file + " has to give " + s.getKey() + " one value");
                }
                settings.put(s.getKey(), s.getValue().asText());
            });
        }
        return settings;
    }

    private static JsonNode yaml(Path file) {
        JsonNode read;
        try {
            read = new YAMLMapper().readTree(file.toFile());
        } catch (IOException e) {
            // What went wrong may quote the file, and that may have something private in it.
            throw new IllegalArgumentException(file + " can't be read as settings");
        }
        if (!read.isObject()) {
            throw new IllegalArgumentException(file + " isn't a list of names and values");
        }
        return read;
    }

    private static int port(String port) {
        if (port == null) {
            return 0;
        }
        if (!port.matches("\\d{1,5}") || Integer.parseInt(port) < 1 || Integer.parseInt(port) > 65535) {
            throw new IllegalArgumentException("--port is a number from 1 to 65535");
        }
        return Integer.parseInt(port);
    }

    private static Map<String, String> options(String[] args, int from) {
        Map<String, String> options = new HashMap<>();
        for (int i = from; i < args.length; i += 2) {
            String name = args[i].startsWith("--") ? args[i].substring(2) : "";
            if (!OPTIONS.get(args[0]).contains(name)) {
                throw new IllegalArgumentException(args[0] + " doesn't take '" + args[i] + "'");
            }
            if (i + 1 == args.length || options.put(name, args[i + 1]) != null) {
                throw new IllegalArgumentException(args[i] + " needs one value");
            }
        }
        return options;
    }

    private static String needed(Map<String, String> options, String name) {
        String value = options.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("it needs --" + name);
        }
        return value;
    }
}
