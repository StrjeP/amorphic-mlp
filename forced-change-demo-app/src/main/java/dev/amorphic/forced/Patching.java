package dev.amorphic.forced;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.builds.Rewrite;
import dev.amorphic.builds.Rewrites;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Patching by rewrite: the AI's rewrite is taken from its recording (the demo never calls a model), proved, and then
 * applied to each service that uses the old library, which costs no tokens. A patched service goes on trial as in slice 3.
 */
final class Patching {

    private static final ObjectMapper JSON = new ObjectMapper();
    static final Address ADDRESS = Address.parse("pkg:rewrite/tidy-dates-upgrade@1.0");
    static final String FROM = "tidy-dates@1.4";
    static final String TO = "tidy-dates@1.5";

    /** What a rewrite has cost and saved: tokens spent writing it, and per use what the AI would have spent without it. */
    record Saving(String service, int tokens, Integer directly, String build) {
    }

    record Listed(String address, String from, String to, String by, int tokens, String state, int changed, int left,
            String reason, List<Saving> uses, int tokensSaved) {
    }

    private final Path env;
    private final Path records;
    private final Services services;
    private final Trials trials;
    private final Rewrites rewrites;
    private final Rewriting rewriting = new Rewriting();

    Patching(Path env, Path records, Services services, Trials trials) {
        this.env = env;
        this.records = records;
        this.services = services;
        this.trials = trials;
        this.rewrites = new Rewrites(records.resolve("rewrites.jsonl"));
    }

    /** Takes the recorded rewrite into the log, unproved. */
    synchronized Listed write() throws IOException {
        JsonNode recorded = recording();
        List<Rewrite.Example> examples = new ArrayList<>();
        for (JsonNode example : recorded.get("examples")) {
            examples.add(new Rewrite.Example(example.get("before").asText(),
                    example.get("after").isNull() ? null : example.get("after").asText()));
        }
        rewrites.write(new Rewrite(ADDRESS, Address.parse("pkg:library/" + FROM), Address.parse("pkg:library/" + TO),
                recorded.get("rewrite").asText(),
                new Rewrite.Made(recorded.get("model").asText(), recorded.get("tokens").get("input").asInt(),
                        recorded.get("tokens").get("output").asInt()), examples));
        return listed(ADDRESS);
    }

    synchronized Listed prove() throws IOException {
        Rewrites.Standing standing = rewrites.standing(ADDRESS);
        Rewriting.Proved proved = rewriting.prove(standing.rewrite(), services.builds().library(FROM),
                services.builds().library(TO));
        rewrites.prove(ADDRESS, proved.changed(), proved.left());
        return listed(ADDRESS);
    }

    /** Rewrites a service's source, builds it and puts it on trial. */
    synchronized Listed apply(String service) throws IOException {
        Rewrites.Standing standing = rewrites.standing(ADDRESS);
        if (standing.state() != Rewrites.State.PROVED) {
            throw new IllegalArgumentException(ADDRESS + " is " + standing.state().name().toLowerCase()
                    + ", and must be proved before it is used");
        }
        Path folder = env.resolve("services").resolve(service);
        services.service(service);
        Declared declared = declared(folder);
        if (!declared.uses().contains(FROM)) {
            throw new IllegalArgumentException(service + "'s own code doesn't use " + FROM
                    + ", so this rewrite has nothing to change there. If it holds the library inside another, "
                    + "that is not ours to rewrite");
        }
        if (trials.all().stream().anyMatch(trial -> trial.service().equals(service))) {
            throw new IllegalArgumentException(service + " has already been patched");
        }
        Path into = records.resolve("patched").resolve(service);
        Files.createDirectories(into);
        int changed = rewriting.apply(standing.rewrite(), services.builds().library(FROM),
                folder.resolve("src"), into.resolve("src"));
        Files.writeString(into.resolve("service.yaml"),
                Files.readString(folder.resolve("service.yaml"), StandardCharsets.UTF_8).replace(FROM, TO),
                StandardCharsets.UTF_8);
        Trials.Trial trial = trials.patch(service);
        rewrites.use(ADDRESS, service, trial.patched());
        return listed(ADDRESS);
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
        JsonNode directly = recording().get("directly");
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
                standing.changed(), standing.left(), standing.reason(), uses, saved);
    }

    Path folder(String service) {
        return env.resolve("services").resolve(service);
    }

    /** What the AI's recorded work cost: writing the rewrite, and changing a service by itself where that was recorded. */
    record Recorded(int rewrite, java.util.Map<String, Integer> directly) {
    }

    Recorded recorded() throws IOException {
        JsonNode recorded = recording();
        java.util.Map<String, Integer> directly = new java.util.LinkedHashMap<>();
        recorded.get("directly").fields().forEachRemaining(entry -> {
            if (entry.getValue().isObject()) {
                directly.put(entry.getKey(),
                        entry.getValue().get("input").asInt() + entry.getValue().get("output").asInt());
            }
        });
        return new Recorded(recorded.get("tokens").get("input").asInt() + recorded.get("tokens").get("output").asInt(),
                directly);
    }

    /** The state of the rewrite in the log, or null when it hasn't been written. */
    Rewrites.State state() {
        try {
            return rewrites.standing(ADDRESS).state();
        } catch (IllegalArgumentException notWritten) {
            return null;
        }
    }

    private JsonNode recording() throws IOException {
        return JSON.readTree(env.resolve("recordings").resolve("tidy-dates-rewrite-1.0.json").toFile());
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
