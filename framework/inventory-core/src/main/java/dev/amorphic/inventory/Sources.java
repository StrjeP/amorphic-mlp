package dev.amorphic.inventory;

import java.time.Duration;

/**
 * Where the inventory's observations come from. In-process they read the app directly; as a
 * separate service they call the app's /admin/address-table and /evidence ({@link HttpSources}).
 */
public final class Sources {

    private Sources() {}

    @FunctionalInterface
    public interface Routing {
        RoutingView current() throws Exception;
    }

    @FunctionalInterface
    public interface Evidence {
        EvidenceView current() throws Exception;
    }

    /** The catalogue as the reader has it, with the state of its copy. */
    @FunctionalInterface
    public interface Catalogues {
        CatalogueView current() throws Exception;
    }

    /**
     * How each running version did on the test cases of the specifications of what it does (spec 05, section 54): the latest
     * run of each instance over each.
     */
    @FunctionalInterface
    public interface Runs {
        java.util.List<dev.amorphic.expectation.EvalRunLog.Entry> current() throws Exception;
    }

    /** What the platforms say is running, and where: the latest report from each ({@link PlatformReport}). */
    @FunctionalInterface
    public interface Platforms {
        Reports current();
    }

    /** @param problems the reports that couldn't be read, and why */
    public record Reports(java.util.List<PlatformReport> reports, java.util.List<String> problems) {
        public static final Reports NONE = new Reports(java.util.List.of(), java.util.List.of());
    }

    /**
     * The reports in {@code folder}, one to a file, each written over by its reader every time it looks. One that can't be
     * read is said to be, and the others are used.
     */
    public static Reports reportsIn(java.nio.file.Path folder) {
        java.util.List<PlatformReport> reports = new java.util.ArrayList<>();
        java.util.List<String> problems = new java.util.ArrayList<>();
        try (var files = java.nio.file.Files.list(folder)) {
            for (var file : files.filter(f -> f.getFileName().toString().endsWith(".json")).sorted().toList()) {
                try {
                    reports.add(PlatformReport.read(java.nio.file.Files.readString(file)));
                } catch (IllegalArgumentException e) {
                    problems.add("the platform's report in " + file.getFileName() + " can't be used: " + e.getMessage());
                } catch (java.io.IOException e) {
                    problems.add("the platform's report in " + file.getFileName() + " can't be read");
                }
            }
        } catch (java.io.IOException e) {
            problems.add("there is no folder of platforms' reports at " + folder);
        }
        return new Reports(reports, problems);
    }

    /** Checks whether a remote binding's service is answering. Must not take longer than {@code timeout}. */
    @FunctionalInterface
    public interface Health {
        HealthCheck check(String url, Duration timeout);
    }

    /** Asks a remote binding's service who it is ({@code /meta}). Must not take longer than {@code timeout}. */
    @FunctionalInterface
    public interface Meta {
        MetaCheck ask(String url, Duration timeout);
    }
}
