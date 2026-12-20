package dev.amorphic.forced;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/**
 * The recorded cases: requests with their right answers, which every build must get right. Those in
 * services/NAME/cases.tsv were there before the story starts; those caught or asked for since join them, in the run's
 * records.
 */
final class Cases {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** @param why what it was recorded for; empty for those that were there from the start */
    record Case(String service, List<String> request, String answer, String why) {
    }

    private final Path env;
    private final Path added;

    Cases(Path env, Path records) {
        this.env = env;
        this.added = records.resolve("cases.jsonl");
    }

    synchronized List<Case> of(String service) throws IOException {
        List<Case> cases = new ArrayList<>();
        for (String line : Files.readAllLines(env.resolve("services").resolve(service).resolve("cases.tsv"))) {
            List<String> fields = List.of(line.split("\t"));
            cases.add(new Case(service, fields.subList(0, fields.size() - 1), fields.get(fields.size() - 1), ""));
        }
        if (Files.exists(added)) {
            for (String line : Files.readAllLines(added)) {
                Case one = JSON.readValue(line, Case.class);
                if (one.service().equals(service)) {
                    cases.add(one);
                }
            }
        }
        return cases;
    }

    /** Adds a case, and says whether it was new. */
    synchronized boolean add(Case one) throws IOException {
        if (of(one.service()).stream().anyMatch(held -> held.request().equals(one.request()))) {
            return false;
        }
        Files.createDirectories(added.toAbsolutePath().getParent());
        Files.writeString(added, JSON.writeValueAsString(one) + "\n", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        return true;
    }
}
