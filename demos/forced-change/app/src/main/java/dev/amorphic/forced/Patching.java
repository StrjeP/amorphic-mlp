package dev.amorphic.forced;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Version;
import dev.amorphic.builds.Rewrite;
import dev.amorphic.builds.Rewrites;
import dev.amorphic.builds.Run;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Patching by rewrite: the AI's rewrite is taken from its recording (the demo never calls a model), proved, approved
 * by a person, and then applied to each service that uses the old library, which costs no tokens. A patched service goes on trial.
 *
 * <p>When a person says a build was caught giving a wrong answer, the version of the rewrite that made it is withdrawn.
 * The next version then goes back over every service patched before, from each one's original code, since patched code
 * has no calls to the old library left to find.
 */
final class Patching {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Address REWRITE = Address.of("rewrite", "tidy-dates-upgrade");
    private static final String FIRST = "1.0";
    static final String FROM = "tidy-dates@1.4";
    static final String TO = "tidy-dates@1.5";
    private static final Pattern RECORDED = Pattern.compile("tidy-dates-rewrite-(\\d+\\.\\d+)\\.json");

    /** What a rewrite has cost and saved: tokens spent writing it, and per use what the AI would have spent without it. */
    record Saving(String service, int tokens, Integer directly, String build) {
    }

    record Listed(String address, String from, String to, String by, int tokens, String state, int changed, int left,
            Approved approved, String reason, List<Saving> uses, int tokensSaved, String text) {
    }

    /** Who approved a rewrite, and the day. */
    record Approved(String by, String on) {
    }

    /** A service gone back over: whether its build changed, and whether the one before was serving. */
    record Again(String service, boolean changed, boolean served, Trials.Trial trial) {
    }

    record Withdrawn(Listed rewrite, String service, List<Run.Difference> joined) {
    }

    private final Path env;
    private final Path records;
    private final Services services;
    private final Trials trials;
    private final Path recordings;
    private final Rewrites rewrites;
    private final Rewriting rewriting = new Rewriting();

    /** @param recordings where the AI's recorded rewrites are, one file for each version */
    Patching(Path env, Path records, Path recordings, Services services, Trials trials) {
        this.env = env;
        this.records = records;
        this.services = services;
        this.trials = trials;
        this.recordings = recordings;
        this.rewrites = new Rewrites(records.resolve("rewrites.jsonl"));
    }

    /** Takes the next recorded version of the rewrite into the log, unproved. A new one is for when one is withdrawn. */
    synchronized Listed write() throws IOException {
        Rewrites.Standing latest = latest();
        if (latest != null && latest.state() != Rewrites.State.WITHDRAWN) {
            throw new IllegalArgumentException(latest.rewrite().address() + " has already been written, and nothing "
                    + "it did has been caught. The next version is written when something is");
        }
        Version next = next();
        if (next == null) {
            throw new IllegalArgumentException("No later version of the rewrite has been recorded yet. "
                    + "scripts/record.py records one, with the maintainer's own key");
        }
        JsonNode recorded = recording(next);
        List<Rewrite.Example> examples = new ArrayList<>();
        for (JsonNode example : recorded.get("examples")) {
            examples.add(new Rewrite.Example(example.get("before").asText(),
                    example.get("after").isNull() ? null : example.get("after").asText()));
        }
        Address address = REWRITE.at(next.toString());
        rewrites.write(new Rewrite(address, Address.parse("pkg:library/" + FROM), Address.parse("pkg:library/" + TO),
                recorded.get("rewrite").asText(),
                new Rewrite.Made(recorded.get("model").asText(), recorded.get("tokens").get("input").asInt(),
                        recorded.get("tokens").get("output").asInt()), examples));
        return listed(address);
    }

    /** Proves the latest version on its own examples, and on those of any earlier one still in use. */
    synchronized Listed prove() throws IOException {
        Rewrites.Standing standing = latest();
        if (standing == null) {
            throw new IllegalArgumentException("No rewrite has been written yet");
        }
        Rewrite rewrite = standing.rewrite();
        List<Rewrite.Example> examples = new ArrayList<>(rewrite.examples());
        examples.addAll(rewrites.owed(rewrite.address()));
        Rewriting.Proved proved = rewriting.prove(new Rewrite(rewrite.address(), rewrite.from(), rewrite.to(),
                rewrite.text(), rewrite.made(), examples), services.builds().library(FROM), services.builds().library(TO));
        rewrites.prove(rewrite.address(), proved.changed(), proved.left());
        return listed(rewrite.address());
    }

    /** A person has read the latest version and says it may be used. A later version needs an approval of its own. */
    synchronized Listed approve(String by) throws IOException {
        Rewrites.Standing standing = latest();
        if (standing == null) {
            throw new IllegalArgumentException("No rewrite has been written yet");
        }
        rewrites.approve(standing.rewrite().address(), by, trials.today());
        return listed(standing.rewrite().address());
    }

    /** Rewrites a service's original source with the latest version, builds it and puts it on trial. */
    synchronized Listed apply(String service) throws IOException {
        Rewrites.Standing standing = approved();
        services.service(service);
        if (!declared(folder(service)).uses().contains(FROM)) {
            throw new IllegalArgumentException(service + "'s own code doesn't use " + FROM
                    + ", so this rewrite has nothing to change there. If it holds the library inside another, "
                    + "that is not ours to rewrite");
        }
        if (stands(service)) {
            throw new IllegalArgumentException(service + " has already been patched with "
                    + standing.rewrite().address());
        }
        patch(standing, service);
        return listed(standing.rewrite().address());
    }

    /** Goes back over every service patched with an earlier version of the rewrite. */
    synchronized List<Again> again() throws IOException {
        Rewrites.Standing standing = approved();
        List<Again> again = new ArrayList<>();
        for (Trials.Trial before : trials.all()) {
            if (!stands(before.service())) {
                Trials.Trial after = patch(standing, before.service());
                again.add(new Again(before.service(), !after.patched().equals(before.patched()), before.took(), after));
            }
        }
        if (again.isEmpty()) {
            throw new IllegalArgumentException("Every patched service already stands on "
                    + standing.rewrite().address());
        }
        return again;
    }

    /**
     * What the AI made of a service when it changed it by itself, where that was recorded: built, and sent the recorded
     * cases. A case caught since can show that this way of patching has the fault too. Null where nothing was recorded.
     */
    synchronized Trials.Tried directly(String service) throws IOException {
        Path recorded = env.resolve("recordings").resolve("direct").resolve(service);
        if (!Files.isDirectory(recorded)) {
            return null;
        }
        Path into = records.resolve("direct").resolve(service);
        try (Stream<Path> files = Files.walk(recorded)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                Path to = into.resolve("src").resolve(recorded.relativize(file));
                Files.createDirectories(to.getParent());
                Files.copy(file, to, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        declareNew(service, into);
        return trials.tried(service, into);
    }

    /** Applies a rewrite to a service's original code, and writes the result where it is told. */
    private void rewrite(Rewrite rewrite, String service, Path into) throws IOException {
        Files.createDirectories(into);
        rewriting.apply(rewrite, services.builds().library(FROM), folder(service).resolve("src"), into.resolve("src"));
        declareNew(service, into);
    }

    /**
     * One use of a rewrite, done again.
     *
     * @param logged   the build the log says it gave
     * @param again    the build it gives now, or null when it gives none
     * @param allowed  who approved the rewrite, or null when nobody did
     * @param approved who had the build take over, or null when nobody did
     * @param serving  whether that build serves now
     */
    record Checked(String rewrite, String state, String service, String logged, String again, boolean same,
            Approved allowed, String approved, boolean serving) {
    }

    /** @param unexplained services whose serving build is no version of ours, nor one a logged rewrite gives again */
    record Audit(List<Checked> uses, List<String> unexplained) {
    }

    /**
     * Does every logged use again, from the rewrite as logged and the service's original code, and compares the build
     * with the one written down. A rewrite is deterministic, so any difference means that something was changed
     * another way. It holds the records to each other and to the code; nobody signs them, so it can't show that they
     * were all rewritten together.
     */
    synchronized Audit audit() throws IOException {
        List<Trials.Decision> decisions = trials.decisions();
        List<Checked> uses = new ArrayList<>();
        Set<String> explained = new HashSet<>();
        for (Rewrites.Standing standing : rewrites.all()) {
            String version = version(standing);
            for (Rewrites.Use use : standing.uses()) {
                String again = again(standing.rewrite(), version, use.service());
                boolean same = use.build().equals(again);
                if (same) {
                    explained.add(use.service() + " " + again);
                }
                String approved = decisions.stream()
                        .filter(one -> one.action().equals("took-over") && one.service().equals(use.service())
                                && one.build().equals(use.build()))
                        .map(Trials.Decision::by).findFirst().orElse(null);
                uses.add(new Checked(standing.rewrite().address().toString(), standing.state().name().toLowerCase(),
                        use.service(), use.build(), again, same,
                        listed(standing.rewrite().address()).approved(), approved,
                        services.service(use.service()).build().hash().equals(use.build())));
            }
        }
        List<String> unexplained = new ArrayList<>();
        for (Services.Service serving : services.all()) {
            String hash = serving.build().hash();
            Services.Service older = services.older(serving.name());
            if (!hash.equals(services.original(serving.name()).build().hash())
                    && !(older != null && hash.equals(older.build().hash())) && !explained.contains(serving.name() + " " + hash)) {
                unexplained.add(serving.name());
            }
        }
        return new Audit(uses, unexplained);
    }

    /** The build a rewrite gives now, or null where it gives none: that too is a difference. */
    private String again(Rewrite rewrite, String version, String service) throws IOException {
        Path into = records.resolve("audit").resolve(version).resolve(service);
        try {
            rewrite(rewrite, service, into);
            return services.load(service, into, "audit-" + version + "-" + service).build().hash();
        } catch (IllegalStateException | Rewriting.Refused noBuild) {
            return null;
        }
    }

    /** Declares that a service's patched source uses the new library. */
    private void declareNew(String service, Path into) throws IOException {
        Files.writeString(into.resolve("service.yaml"),
                Files.readString(folder(service).resolve("service.yaml"), StandardCharsets.UTF_8).replace(FROM, TO),
                StandardCharsets.UTF_8);
    }

    private Trials.Trial patch(Rewrites.Standing standing, String service) throws IOException {
        String version = version(standing);
        rewrite(standing.rewrite(), service, trials.source(service, version));
        Trials.Trial trial = trials.patch(service, version);
        rewrites.use(standing.rewrite().address(), service, trials.hash(service));
        return trial;
    }

    /**
     * A person says the original was right about what a service's held build answered differently. Those requests join
     * its recorded cases, and the version of the rewrite that made the build is withdrawn, for every service.
     */
    synchronized Withdrawn withdraw(String service, String by) throws IOException {
        Rewrites.Standing standing = approved();
        List<Run.Difference> joined = trials.caught(service, by);
        Run.Difference first = joined.get(0);
        rewrites.withdraw(standing.rewrite().address(), service + " was asked " + String.join(", ", first.request())
                + ", and the patched build said " + first.got() + " where the right answer is " + first.wanted());
        return new Withdrawn(listed(standing.rewrite().address()), service, joined);
    }

    /** Only a build made by a rewrite still in use may take over. */
    synchronized Trials.Decision takeOver(String service, String by) throws IOException {
        for (Trials.Trial trial : trials.all()) {
            if (trial.service().equals(service) && !trial.took() && !stands(service)) {
                throw new IllegalArgumentException("The patched build of " + service + " was made by rewrite " + trial.rewrite()
                        + ", which has been withdrawn. Go back over it with the next version first");
            }
        }
        return trials.takeOver(service, by);
    }

    /** Whether a service has been patched, by a version of the rewrite that is still in use. */
    synchronized boolean stands(String service) throws IOException {
        for (Trials.Trial trial : trials.all()) {
            if (trial.service().equals(service)) {
                return rewrites.standing(REWRITE.at(trial.rewrite())).state() != Rewrites.State.WITHDRAWN;
            }
        }
        return false;
    }

    /** The latest version, which a person must have approved. */
    private Rewrites.Standing approved() {
        Rewrites.Standing standing = latest();
        if (standing == null) {
            throw new IllegalArgumentException("No rewrite has been written yet");
        }
        if (standing.state() != Rewrites.State.APPROVED) {
            throw new IllegalArgumentException(standing.rewrite().address() + " is "
                    + standing.state().name().toLowerCase() + switch (standing.state()) {
                        case WRITTEN -> ", and must be proved and then approved before it is used";
                        case PROVED -> ", and a person must approve it before it is used";
                        default -> ". The next version must be written, proved and approved";
                    });
        }
        return standing;
    }

    /** The version written last, or null before the first. */
    private Rewrites.Standing latest() {
        List<Rewrites.Standing> all = rewrites.all();
        return all.isEmpty() ? null : all.get(all.size() - 1);
    }

    private static String version(Rewrites.Standing standing) {
        return standing.rewrite().address().version().orElseThrow().toString();
    }

    /** The lowest recorded version later than any written, or null. */
    private Version next() throws IOException {
        Rewrites.Standing latest = latest();
        try (Stream<Path> found = Files.list(recordings)) {
            return found.map(file -> RECORDED.matcher(file.getFileName().toString()))
                    .filter(Matcher::matches).map(name -> Version.parse(name.group(1)))
                    .filter(one -> latest == null || one.isNewerThan(Version.parse(version(latest))))
                    .min(Comparator.naturalOrder()).orElse(null);
        }
    }

    synchronized List<Listed> all() throws IOException {
        List<Listed> all = new ArrayList<>();
        for (Rewrites.Standing standing : rewrites.all()) {
            all.add(listed(standing.rewrite().address()));
        }
        return all;
    }

    private Listed listed(Address address) throws IOException {
        Rewrites.Standing standing = rewrites.standing(address);
        JsonNode directly = recording(Version.parse(FIRST)).get("directly");
        List<Saving> uses = new ArrayList<>();
        int saved = 0;
        for (Rewrites.Use use : standing.uses()) {
            JsonNode cost = directly.get(use.service());
            Integer tokens = cost == null ? null : cost.get("input").asInt() + cost.get("output").asInt();
            saved += tokens == null ? 0 : tokens;
            uses.add(new Saving(use.service(), 0, tokens, use.build()));
        }
        Rewrite rewrite = standing.rewrite();
        return new Listed(address.toString(), rewrite.from().toString(), rewrite.to().toString(),
                rewrite.made().by(), rewrite.made().tokens(), standing.state().name().toLowerCase(),
                standing.changed(), standing.left(),
                standing.approval() == null ? null
                        : new Approved(standing.approval().by(), standing.approval().on().toString()),
                standing.reason(), uses, saved, rewrite.text());
    }

    Path folder(String service) {
        return env.resolve("services").resolve(service);
    }

    /**
     * What the AI's recorded work cost: writing the version of the rewrite in hand, or the next one, and changing a
     * service by itself where that was recorded.
     *
     * @param estimated whether the next version isn't recorded yet, so the cost shown is the first one's
     */
    record Recorded(int rewrite, boolean estimated, Map<String, Integer> directly) {
    }

    synchronized Recorded recorded() throws IOException {
        Rewrites.Standing latest = latest();
        Version asked = latest != null && latest.state() != Rewrites.State.WITHDRAWN
                ? latest.rewrite().address().version().orElseThrow() : next();
        JsonNode first = recording(Version.parse(FIRST));
        JsonNode tokens = (asked == null ? first : recording(asked)).get("tokens");
        Map<String, Integer> directly = new LinkedHashMap<>();
        first.get("directly").fields().forEachRemaining(entry -> {
            if (entry.getValue().isObject()) {
                directly.put(entry.getKey(),
                        entry.getValue().get("input").asInt() + entry.getValue().get("output").asInt());
            }
        });
        return new Recorded(tokens.get("input").asInt() + tokens.get("output").asInt(), asked == null, directly);
    }

    /** The state of the latest version in the log, or null when none has been written. */
    synchronized Rewrites.State state() {
        Rewrites.Standing latest = latest();
        return latest == null ? null : latest.state();
    }

    private JsonNode recording(Version version) throws IOException {
        return JSON.readTree(recordings.resolve("tidy-dates-rewrite-" + version + ".json").toFile());
    }

    record Declared(List<String> uses) {
    }

    static Declared declared(Path folder) throws IOException {
        var yaml = new ObjectMapper(new com.fasterxml.jackson.dataformat.yaml.YAMLFactory());
        JsonNode service = yaml.readTree(folder.resolve("service.yaml").toFile());
        List<String> uses = new ArrayList<>();
        service.get("uses").forEach(use -> uses.add(use.asText()));
        return new Declared(uses);
    }
}
