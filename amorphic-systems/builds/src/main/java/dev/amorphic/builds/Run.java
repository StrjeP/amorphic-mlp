package dev.amorphic.builds;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * One go at showing that a build does what it should: requests sent to it, and what it answered beside what was wanted.
 * The evidence belongs to the build, by its hash, so a changed build starts with none.
 *
 * @param build   the hash of the build tried
 * @param kind    how it was tried
 * @param day     the day of the requests; null for recorded cases
 * @param differs the requests answered otherwise than wanted
 */
public record Run(String build, Kind kind, LocalDate day, int compared, List<Difference> differs) {

    public enum Kind {
        /** Recorded cases, each with its right answer. */
        CASES,
        /** Requests as they arrive: wanted is what the serving build answered. */
        LIVE,
        /** Requests recorded earlier, sent again: wanted is what the serving build answers. */
        REPLAY
    }

    public record Difference(List<String> request, String wanted, String got) {

        public Difference {
            request = List.copyOf(request);
        }
    }

    public Run {
        differs = List.copyOf(differs);
    }

    public int matched() {
        return compared - differs.size();
    }

    /**
     * Sends each request to the build.
     *
     * @param wanted what each request should be answered, from the recorded case or from the serving build
     */
    public static Run of(String build, Kind kind, LocalDate day, List<List<String>> requests,
            Function<List<String>, String> wanted, Function<List<String>, String> tried) {
        List<Difference> differs = new ArrayList<>();
        for (List<String> request : requests) {
            String should = wanted.apply(request);
            String got = tried.apply(request);
            if (!got.equals(should)) {
                differs.add(new Difference(request, should, got));
            }
        }
        return new Run(build, kind, day, requests.size(), differs);
    }
}
