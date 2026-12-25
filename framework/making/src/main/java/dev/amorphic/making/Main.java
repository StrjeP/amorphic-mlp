package dev.amorphic.making;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Decisions;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.concierge.Accept;
import dev.amorphic.concierge.Concierge;
import dev.amorphic.concierge.Limits;
import dev.amorphic.concierge.Request;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.RemoteInventory;
import java.io.IOException;
import java.io.PrintStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/** The command for whoever asked for something: {@code help} says what it can do. */
public final class Main {

    static final String HELP = """
            Finds something that can answer you. If nothing running can, it proposes what could be made, and starts it here once
            it is approved.

              ask <what> [--as <who asks>] [--over rest|envelope] [--accept single|running|known|new]
                  [--near <place or instance>] [--only <place>]
                  [--most-memory <amount>] [--most-processors <number>] [--start-within <time>]
                                                    what to use, or what could be done. Only new tests and proposes anything.
                                                    Near prefers whatever is closest to you, and only has nothing from anywhere
                                                    else. The last three are the most you will allow for one that has to be
                                                    started or made, such as "100 MB", 0.5 and 2m
              list                                  what was started here, and what is newer than it was made from
              propose                               test what could take the place of whatever is out of date, and propose it
              waiting                               what is proposed, and who still has to agree
              approve <proposal> --by <name> --as <team>
              decline <proposal> --by <name> --as <team> --why <reason>
              take-back <proposal> --by <name> --as <team> --why <reason>
                                                    undo your team's yes, while somebody else still has to agree
              start <recipe> --by <name> --as <who asked> [--settings <file>] [--port <number>]
                                                    start one, and stop what it takes the place of
              stop <instance> --by <name> --as <whose it is> --why <reason>
              share <instance> --by <name> --as <team> --why <what for>
                                                    ask its owner whether your team may use it too
              give-up <instance> --by <name> --as <team> --why <reason> [--until <yyyy-mm-dd>]
                                                    say that your team doesn't need it any more. If it is yours, whoever
                                                    shares it is asked to take it over, and you keep it until that day

            <what> is what you need, such as pkg:kitchen/larder.
            <place> is one that the catalogue or a platform knows, such as pkg:place.region/paris.
            <proposal> is its name in the list of what is waiting, such as larder-over-rest-1.0.
            <instance> is what was started, such as larder-over-rest-1.0-1.
            <recipe> is one that was approved, such as pkg:recipe/larder-over-rest@1.0.
            --settings is a file with what the module has to be given, such as  stock: /home/larder/stock.json
            --where <file> says where everything is. Without it, making.yaml.

            It starts only what was approved, and only for whoever owns it. What it proposes changes nothing until the
            people it concerns agree, and it believes whoever says that they are one of them.""";

    private static final Map<String, Set<String>> OPTIONS = Map.ofEntries(
            Map.entry("ask", Set.of("as", "over", "accept", "near", "only", "most-memory", "most-processors", "start-within", "where")),
            Map.entry("list", Set.of("where")),
            Map.entry("propose", Set.of("where")),
            Map.entry("waiting", Set.of("where")),
            Map.entry("approve", Set.of("by", "as", "where")),
            Map.entry("decline", Set.of("by", "as", "why", "where")),
            Map.entry("take-back", Set.of("by", "as", "why", "where")),
            Map.entry("start", Set.of("by", "as", "settings", "port", "where")),
            Map.entry("stop", Set.of("by", "as", "why", "where")),
            Map.entry("share", Set.of("by", "as", "why", "where")),
            Map.entry("give-up", Set.of("by", "as", "why", "until", "where")));
    private static final Duration LOOK = Duration.ofSeconds(5);

    /** Those that aren't about one thing. */
    private static final Set<String> OF_ALL = Set.of("list", "propose", "waiting");

    /** Held on to, or the setting would be forgotten. */
    private static final java.util.logging.Logger QUIET = java.util.logging.Logger.getLogger("dev.amorphic");

    private record Here(Making making, Running running, Owners owners, Shares shares, Turn turn) {}

    private final Function<String, Inventory> inventories;
    private final Clock clock;
    private final PrintStream out;

    Main(Function<String, Inventory> inventories, Clock clock, PrintStream out) {
        this.inventories = inventories;
        this.clock = clock;
        this.out = out;
    }

    public static void main(String[] args) {
        // Whoever runs this wants the answer, and not that the catalogue noticed its own change. Warnings still show.
        QUIET.setLevel(java.util.logging.Level.WARNING);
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
            boolean ofAll = OF_ALL.contains(args[0]);
            if (!ofAll && (args.length < 2 || args[1].startsWith("--"))) {
                throw new IllegalArgumentException("say what to " + args[0]);
            }
            Map<String, String> options = options(args, ofAll ? 1 : 2);
            return switch (args[0]) {
                case "list" -> list(here(options));
                case "propose" -> propose(here(options));
                case "waiting" -> waiting(here(options));
                case "share", "give-up" -> owners(args[0], Instance.name(args[1]), options);
                case "ask" -> ask(Address.parse(args[1]), options);
                case "approve", "decline", "take-back" -> answer(args[0], args[1], options);
                default -> run(args[0], args[1], options);
            };
        } catch (IllegalArgumentException e) {
            out.println(e.getMessage() + "\nTry: help");
            return 2;
        } catch (RuntimeException e) {
            // Something it needs can't be read or written, so nothing can be said to have been approved.
            out.println(e.getMessage());
            return 1;
        }
    }

    /** Somebody needs something. They are told what to use, or what could be done if they will go further. */
    private int ask(Address wanted, Map<String, String> options) {
        Request request = new Request(wanted, options.get("as"), options.get("over"), place(options.get("near")), place(options.get("only")))
                .accepting(options.containsKey("accept") ? Accept.of(options.get("accept")) : null)
                .within(Limits.of(options.get("most-memory"), options.get("most-processors"), options.get("start-within")));
        Here here = here(options);
        // Only that can write anything down as proposed, so nobody else has to wait their turn.
        Reply reply = request.accept() != Accept.NEW ? here.making().ask(request, LOOK)
                : here.turn().take(() -> here.making().ask(request, LOOK), why -> {
                    throw new IllegalStateException(why);
                });
        out.println(Listing.of(reply));
        return reply instanceof Reply.No || reply instanceof Reply.CannotTell ? 1 : 0;
    }

    /** Starts or stops something. */
    private int run(String what, String which, Map<String, String> options) {
        String by = needed(options, "by");
        String as = needed(options, "as");
        Running.Outcome outcome = what.equals("start")
                ? here(options).running().start(Address.parse(which), by, as, settings(options.get("settings")), port(options.get("port")))
                : here(options).running().stop(Instance.name(which), by, as, needed(options, "why"));
        out.println(Listing.of(outcome));
        return outcome instanceof Running.Refused ? 1 : 0;
    }

    /** Asks to share something, or gives it up. */
    private int owners(String what, Address instance, Map<String, String> options) {
        String by = needed(options, "by");
        String as = needed(options, "as");
        String why = needed(options, "why");
        LocalDate until = day(options.get("until"));
        Here here = here(options);
        Owners.Outcome outcome = here.turn().take(() -> what.equals("share") ? here.owners().share(instance, by, as, why)
                : here.owners().giveUp(instance, by, as, why, until), Owners.Refused::new);
        out.println(Listing.of(outcome));
        return outcome instanceof Owners.Refused ? 1 : 0;
    }

    private int waiting(Here here) {
        List<Making.Open> all = Stream.concat(here.making().proposals().stream(), here.owners().proposals().stream()).toList();
        if (all.isEmpty()) {
            out.println("nothing is waiting for anybody");
        }
        all.forEach(o -> out.println(Listing.of(o.proposal(), o.standing()) + (o.standing().complete()
                ? "\n    everybody has agreed, but it couldn't be written. Agree again once that is put right" : "")));
        return 0;
    }

    /** Somebody agrees to a proposal, turns it down, or takes back that they agreed. */
    private int answer(String what, String id, Map<String, String> options) {
        String by = needed(options, "by");
        String as = needed(options, "as");
        String why = what.equals("approve") ? null : needed(options, "why");
        Here here = here(options);
        Approvals.Answer answer = here.turn().take(() -> {
            boolean theirs = here.owners().has(id);
            return switch (what) {
                case "approve" -> theirs ? here.owners().approve(id, by, as) : here.making().approve(id, by, as);
                case "decline" -> theirs ? here.owners().decline(id, by, as, why) : here.making().decline(id, by, as, why);
                default -> theirs ? new Approvals.Answer.Refused("nobody has answered " + id + " yet, so there is nothing to take back")
                        : here.making().withdraw(id, by, as, why);
            };
        }, Approvals.Answer.Refused::new);
        out.println(Listing.of(answer));
        // It may have been proposed again since they last looked, so this is what they agreed to.
        if (answer instanceof Approvals.Answer.Waiting) {
            here.making().proposals().stream().filter(o -> o.proposal().id().equals(id))
                    .forEach(o -> out.println(Listing.of(o.proposal(), o.standing())));
        }
        if (answer instanceof Approvals.Answer.Complete c) {
            if (Set.of(Making.KIND, Making.ANOTHER).contains(c.proposal().kind())) {
                out.println(c.proposal().details().get("team").asText() + " may start it");
            }
        }
        return answer instanceof Approvals.Answer.Refused ? 1 : 0;
    }

    private int list(Here here) {
        Running running = here.running();
        List<Made> all = running.all();
        if (all.isEmpty()) {
            out.println("nothing was started here, or it was all stopped");
            return 0;
        }
        Map<Made, Running.OutOfDate> old = new HashMap<>();
        running.outOfDate(LOOK).forEach(o -> old.put(o.made(), o));
        all.forEach(m -> out.println((old.containsKey(m) ? Listing.of(old.get(m))
                : Listing.of(m) + (running.isThere(m) ? "" : "\n    it has stopped by itself")) + Listing.also(here.shares().inWords(m))));
        return 0;
    }

    /** Nobody has to say who they are: it is the system that proposes, and whoever runs this only sets it off. */
    private int propose(Here here) {
        Running running = here.running();
        List<Running.OutOfDate> old = running.outOfDate(LOOK);
        if (old.isEmpty()) {
            out.println("nothing that was started here is out of date");
            return 0;
        }
        boolean all = true;
        for (Running.OutOfDate o : old) {
            out.println(Listing.of(o));
            if (o.newer().replaceable()) {
                Making.Again again = here.turn().take(() -> running.again(o), why -> new Making.Again(null, null, why));
                out.println(Listing.of(again));
                all &= again.why() == null;
            }
        }
        return all ? 0 : 1;
    }

    /** What the settings file says: where the catalogue, the inventory, the records and the builds are. */
    private Here here(Map<String, String> options) {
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
                Address.parse(said.get("address").asText()), clock, Runnable::run).writers(Set.of(Approvals.GOVERNOR));
        Inventory inventory = inventories.apply(said.get("inventory").asText());
        Shares shares = new Shares(records, clock);
        Concierge concierge = new Concierge(() -> catalogue.listing().catalogue(), () -> catalogue.listing().places(),
                () -> catalogue.listing().recipesOfParts(), inventory, (version, where) -> false, records.resolve("asked.jsonl"), clock,
                shares);
        Function<Address, List<Path>> files = v -> builds.getOrDefault(v, List.of());
        Map<Address, FrontTests.Layer> layers = new HashMap<>();
        fronts.forEach((version, program) -> layers.put(version, Programs.tried(program, files,
                recipe -> Making.longest(recipe, catalogue.listing()).orElse(Programs.LONGEST))));
        Tests tests = new FrontTests(layers, v -> build(v, files.apply(v)), s -> catalogue.schema(s).chosen().orElseThrow(
                () -> new IllegalArgumentException("there is no " + s + " in the catalogue")).text());
        Decisions decisions = new FileDecisions(records.resolve("decisions.jsonl"));
        Making making = new Making(concierge, catalogue, tests, decisions,
                records.resolve("wanted.jsonl"), shares, clock);
        return new Here(making, new Running(making, catalogue, inventory, fronts, files, records, clock),
                new Owners(making, catalogue, decisions, records, clock), shares, new Turn(records));
    }

    /** The module's own files, so that what is tried is the version that would be started. */
    private static ClassLoader build(Address version, List<Path> files) {
        if (files.isEmpty()) {
            throw new IllegalArgumentException("nobody has said where the files of " + version + " are");
        }
        return new URLClassLoader(files.stream().map(Main::url).toArray(URL[]::new), Main.class.getClassLoader());
    }

    private static URL url(Path file) {
        try {
            return file.toUri().toURL();
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException(file + " can't be read", e);
        }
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

    private static Address place(String place) {
        return place == null ? null : Address.parse(place);
    }

    private static LocalDate day(String day) {
        try {
            return day == null ? null : LocalDate.parse(day);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("--until is a day, such as 2027-01-31");
        }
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
