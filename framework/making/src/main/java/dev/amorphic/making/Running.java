package dev.amorphic.making;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.CatalogueSource;
import dev.amorphic.catalogue.FilledRecipe;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.front.RestForm;
import dev.amorphic.front.Serve;
import dev.amorphic.inventory.HttpHealthProbe;
import dev.amorphic.inventory.HttpMetaProbe;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.MetaCheck;
import dev.amorphic.inventory.Notice;
import dev.amorphic.records.JsonLines;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.math.RoundingMode;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * What was made from recipes and runs on this computer (docs/history/parts-plan.md, step 4). It starts only what was approved, and
 * only when the person who asked for it says so: nothing here acts by itself. Each is an ordinary Java program, which goes on
 * running when whatever started it has gone.
 */
public final class Running {

    /** Used if the recipe names no template, so nobody has said how long it may take. */
    private static final Duration LONGEST = Duration.ofMinutes(3);
    private static final Duration ASK = Duration.ofSeconds(2);
    private static final Refused BUSY = new Refused("something else is being started or stopped here: try again in a moment");

    /**
     * How one version of a front is run as a program of its own.
     *
     * @param files what it is made of: folders and jar files
     * @param main  the class to run, which reads {@link Serve.What} as {@link Serve} does
     */
    public record Program(List<Path> files, String main) {
        public Program {
            files = List.copyOf(files);
        }
    }

    /** What came of being asked to start or stop something. */
    public sealed interface Outcome {}

    /**
     * It answers as itself, and callers can be sent to it.
     *
     * @param instead what was stopped because this takes its place, or null
     */
    public record Started(Made made, Made instead) implements Outcome {}

    public record Stopped(Made made) implements Outcome {}

    /** Nothing was done, or it was undone, and why. */
    public record Refused(String why) implements Outcome {}

    private final Making making;
    private final CatalogueSource catalogue;
    private final Inventory inventory;
    private final Map<Address, Program> fronts;
    private final Function<Address, List<Path>> builds;
    private final Path dir;
    private final Clock clock;

    /**
     * @param inventory told before anything starts or stops, so that it knows where to look
     * @param fronts    the fronts that can be run here, each by its exact version
     * @param builds    the files of a module's build; empty if they aren't here
     * @param dir       where the record of what was started is kept, and what each program prints
     */
    public Running(Making making, CatalogueSource catalogue, Inventory inventory, Map<Address, Program> fronts,
            Function<Address, List<Path>> builds, Path dir, Clock clock) {
        this.making = Objects.requireNonNull(making);
        this.catalogue = Objects.requireNonNull(catalogue);
        this.inventory = Objects.requireNonNull(inventory);
        this.fronts = Map.copyOf(fronts);
        this.builds = Objects.requireNonNull(builds);
        this.dir = Objects.requireNonNull(dir);
        this.clock = Objects.requireNonNull(clock);
    }

    /** Everything that was started and that nobody has stopped, oldest first, whether or not it is still there. */
    public List<Made> all() {
        Map<String, Made> last = new LinkedHashMap<>();
        lines().forEach(m -> last.put(m.instance(), m));
        return last.values().stream().filter(m -> Made.STARTED.equals(m.happened())).toList();
    }

    /** Whether {@code made} is still running here. */
    public boolean isThere(Made made) {
        return process(made).isPresent();
    }

    /**
     * Starts one from {@code recipe}, and waits until it answers as itself. If the recipe takes the place of another, what was
     * made from that is stopped afterwards, so callers always have one to use.
     *
     * @param by       who is starting it, by name
     * @param as       whom they answer for: whoever asked for it
     * @param settings what the module has to be given; these aren't kept
     * @param port     where to put it, or 0 for any that is free
     */
    public Outcome start(Address recipe, String by, String as, Map<String, String> settings, int port) {
        return alone(() -> startIt(recipe, by, as, settings, port));
    }

    private Outcome startIt(Address recipe, String by, String as, Map<String, String> settings, int port) {
        Optional<Refused> nobody = notAPerson(by, "start");
        if (nobody.isPresent()) {
            return nobody.get();
        }
        Optional<Making.Approved> approved = making.approved(recipe);
        if (approved.isEmpty()) {
            return new Refused(recipe + " hasn't been approved here, and only what was approved can be started");
        }
        String owner = approved.get().owner();
        if (!owner.equals(as != null ? as : by)) {
            return new Refused(recipe + " was approved for " + owner + ", who would own what is made from it, so nobody else can"
                    + " start it");
        }
        List<Made> before = of(recipe);
        Optional<Made> there = before.stream().filter(this::isThere).findFirst();
        if (there.isPresent()) {
            return new Refused(there.get().instance() + " was made from it already, and runs at " + there.get().where()
                    + ". One was approved, and not two");
        }
        CatalogueCopy now = catalogue.listing();
        FilledRecipe filled;
        try {
            filled = now.recipesOfParts().filled(recipe);
            filled.check(Map.of(filled.recipe().front().work(), settings));
        } catch (IllegalArgumentException e) {
            return new Refused(e.getMessage());
        }
        Address front = filled.parts().get(filled.recipe().front().part());
        FilledRecipe.Module module = filled.filled().get(filled.recipe().front().work());
        List<Path> files = builds.apply(module.address());
        if (!fronts.containsKey(front) || files.isEmpty()) {
            return new Refused("nobody has said where the files of " + (files.isEmpty() ? module.address() : front) + " are, so "
                    + recipe + " can't be started here");
        }
        int at;
        try (ServerSocket free = new ServerSocket(port, 1, InetAddress.getLoopbackAddress())) {
            at = free.getLocalPort();
        } catch (IOException | IllegalArgumentException e) {
            return new Refused("it can't be put at port " + port + ": " + e.getMessage());
        }
        // One that stopped by itself is finished with, before another takes over from it.
        before.forEach(m -> end(m, by, "it had stopped by itself"));

        Instance host = new Instance("pkg:instance/" + Instance.partName(recipe) + "-" + (count(recipe) + 1), recipe, null);
        Instance part = Instance.part(host, Instance.partName(module.address()), module.address());
        Serve.What what = new Serve.What(InstanceRef.of(host), InstanceRef.of(part), module.starts(), settings, module.answers(),
                making.schema(module.answers()), RestForm.path(module.address()), at);
        String where = "http://localhost:" + at;
        if (inventory.tell(new Notice(Notice.Planned.STARTING, recipe, where, by, null), ASK) instanceof Inventory.NotNoted n) {
            return new Refused("the inventory can't be told about it, so nobody would be sent there: " + n.reason());
        }
        Path log = dir.resolve("logs").resolve(host.address().name() + ".log");
        Process process = null;
        Optional<String> wrong;
        try {
            process = launch(fronts.get(front), files, filled, what, log);
            wrong = waitFor(process, host, where, Making.longest(filled, now).orElse(LONGEST), log);
        } catch (IOException e) {
            wrong = Optional.of(String.valueOf(e.getMessage()));
        }
        if (wrong.isPresent()) {
            if (process != null) {
                finish(process.toHandle());
            }
            inventory.tell(new Notice(Notice.Planned.STOPPING, recipe, where, by, "it didn't start"), ASK);
            return new Refused("it didn't start: " + wrong.get());
        }
        Made made = new Made(Made.SCHEMA, clock.instant(), Made.STARTED, host.address().toString(), recipe.toString(), owner, by,
                where, process.pid(), process.toHandle().info().startInstant().orElse(null), null);
        try {
            JsonLines.append(record(), made);
        } catch (RuntimeException e) {
            finish(process.toHandle());
            inventory.tell(new Notice(Notice.Planned.STOPPING, recipe, where, by, "it couldn't be recorded"), ASK);
            return new Refused("it was stopped again, because it couldn't be recorded: " + e.getMessage());
        }
        Made instead = null;
        if (approved.get().instead() != null) {
            for (Made old : of(approved.get().instead())) {
                instead = end(old, by, made.instance() + " takes its place");
            }
        }
        return new Started(made, instead);
    }

    /** Stops {@code instance}, for {@code why}. Only for whoever owns it. */
    public Outcome stop(Address instance, String by, String as, String why) {
        return alone(() -> stopIt(instance, by, as, why));
    }

    /** Two commands at the same moment could each start one, so only one at a time may start or stop anything. */
    private Outcome alone(Supplier<Outcome> what) {
        try {
            Files.createDirectories(dir);
            try (FileChannel file = FileChannel.open(dir.resolve("made.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock lock = file.tryLock()) {
                return lock == null ? BUSY : what.get();
            }
        } catch (OverlappingFileLockException e) {
            return BUSY;
        } catch (IOException e) {
            return new Refused("nothing can be recorded in " + dir + ": " + e.getMessage());
        }
    }

    private Outcome stopIt(Address instance, String by, String as, String why) {
        Optional<Refused> nobody = notAPerson(by, "stop");
        if (nobody.isPresent()) {
            return nobody.get();
        }
        if (why == null || why.isBlank()) {
            return new Refused("say why, so that whoever used it can be told");
        }
        Optional<Made> found = all().stream().filter(m -> Instance.same(m.instance(), instance.toString())).findFirst();
        if (found.isEmpty()) {
            return new Refused("nothing called " + instance + " was started here and still runs");
        }
        if (!found.get().owner().equals(as != null ? as : by)) {
            return new Refused(instance + " belongs to " + found.get().owner() + ", so nobody else can stop it");
        }
        return new Stopped(end(found.get(), by, why));
    }

    /** Something running that was made from what isn't the latest any more, or soon won't be. */
    public record OutOfDate(Made made, Making.Newer newer) {}

    /** Everything running here that was made from an older recipe or module, or for which something newer is waiting. */
    public List<OutOfDate> outOfDate(Duration timeout) {
        return all().stream().filter(this::isThere)
                .map(m -> new OutOfDate(m, making.newer(Address.parse(m.recipe()), m.owner(), timeout)))
                .filter(o -> !o.newer().why().isEmpty() || !o.newer().waiting().isEmpty()).toList();
    }

    /** What would take the place of each thing that is out of date: tested, and proposed to the people it concerns. */
    public Map<OutOfDate, Making.Again> again(Duration timeout) {
        Map<OutOfDate, Making.Again> all = new LinkedHashMap<>();
        outOfDate(timeout).stream().filter(o -> o.newer().replaceable())
                .forEach(o -> all.put(o, making.again(Address.parse(o.made().recipe()), o.made().owner(), o.newer())));
        return all;
    }

    private static Optional<Refused> notAPerson(String by, String doing) {
        if (by == null || by.isBlank()) {
            return Optional.of(new Refused("say who you are, to " + doing + " something"));
        }
        return Making.isTheSystem(by) ? Optional.of(new Refused("the system doesn't " + doing + " anything: a person does"))
                : Optional.empty();
    }

    private Path record() {
        return dir.resolve("made.jsonl");
    }

    private List<Made> lines() {
        return new JsonLines<>(record(), Made.class).all();
    }

    private List<Made> of(Address recipe) {
        return all().stream().filter(m -> Address.parse(m.recipe()).equals(recipe)).toList();
    }

    private long count(Address recipe) {
        return lines().stream().filter(m -> Made.STARTED.equals(m.happened()) && Address.parse(m.recipe()).equals(recipe)).count();
    }

    private static Process launch(Program front, List<Path> module, FilledRecipe filled, Serve.What what, Path log)
            throws IOException {
        Files.createDirectories(log.getParent());
        List<Path> files = new ArrayList<>(front.files());
        module.stream().filter(f -> !files.contains(f)).forEach(files::add);
        ProcessBuilder command = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                // Java needs room for itself too, so what the module and the front can fill is half of what was agreed.
                "-Xmx" + Math.max(8, filled.room().memory() / 2 / (1 << 20)) + "m",
                "-XX:ActiveProcessorCount=" + filled.room().processors().setScale(0, RoundingMode.CEILING),
                "-cp", files.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)), front.main())
                .redirectErrorStream(true).redirectOutput(log.toFile());
        // Whoever starts it may have passwords in their own settings, and it was only approved for what it was given.
        command.environment().clear();
        Process process = command.start();
        try (OutputStream in = process.getOutputStream()) {
            in.write(what.json());
        } catch (IOException e) {
            // It has gone already. What it printed says why.
        }
        return process;
    }

    /** Waits until it answers as itself, or says what went wrong. */
    private static Optional<String> waitFor(Process process, Instance host, String where, Duration longest, Path log) {
        HttpMetaProbe meta = new HttpMetaProbe();
        long until = System.nanoTime() + longest.toNanos();
        try {
            while (System.nanoTime() < until) {
                MetaCheck who = meta.ask(where, ASK);
                if (who.answered() && Instance.same(who.identity(), host.identity())
                        && host.realises().toString().equals(who.realises()) && new HttpHealthProbe().check(where, ASK).healthy()) {
                    return Optional.empty();
                }
                if (process.waitFor(50, TimeUnit.MILLISECONDS)) {
                    return Optional.of(last(log));
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.of("it was interrupted");
        }
        return Optional.of("it didn't answer as " + host.address() + " in time. What it printed is in " + log);
    }

    private static String last(Path log) {
        try {
            return Files.readAllLines(log).stream().filter(l -> !l.isBlank()).reduce((a, b) -> b)
                    .orElse("it stopped, and said nothing");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The inventory is told first, so that nobody is sent to it while it stops, and its silence isn't taken for a fault. */
    private Made end(Made made, String by, String why) {
        inventory.tell(new Notice(Notice.Planned.STOPPING, Address.parse(made.recipe()), made.where(), by, why), ASK);
        process(made).ifPresent(Running::finish);
        Made stopped = made.stopped(clock.instant(), by, why);
        JsonLines.append(record(), stopped);
        return stopped;
    }

    /** The program, only if it is surely the one that was started: its number may have been given to another since. */
    private static Optional<ProcessHandle> process(Made made) {
        return ProcessHandle.of(made.pid()).filter(ProcessHandle::isAlive)
                .filter(p -> made.began() != null && p.info().startInstant().filter(made.began()::equals).isPresent());
    }

    private static void finish(ProcessHandle process) {
        process.destroy();
        try {
            process.onExit().get(10, TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            process.destroyForcibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }
}
