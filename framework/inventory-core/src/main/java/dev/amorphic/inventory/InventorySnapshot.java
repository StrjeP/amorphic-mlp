package dev.amorphic.inventory;

import com.fasterxml.jackson.annotation.JsonInclude;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.expectation.EvalRun;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One observation of the system. Immutable, and built fresh on every call.
 *
 * @param ready           true when every remote address answers /health as the version routed there, the evidence belongs to the live
 *                        table's generation, and there is enough of it to judge
 * @param notReadyBecause why it isn't ready, in plain words (empty when ready)
 * @param placements      what the live table routes, and how each address is doing
 * @param catalogue       every catalogued version and how it is currently used
 * @param problems        mismatches between the table and the catalogue; reported, not acted on
 * @param catalogueCache   the state of the catalogue copy this observation used (spec 05), or null if not known
 * @param standings       where each version stands, everywhere it has been seen or expected (spec 07, section 5)
 * @param declared        every instance that was declared, and where; empty if this inventory wasn't told
 * @param whereabouts     what the platforms say is running, and where (spec 10, section 8), with problems of its own; null if
 *                        this inventory wasn't told of any platform
 * @param shown           how each running version did on the test cases of each specification of what it does (spec 05,
 *                        section 54); empty if it hasn't been sent any, or this inventory wasn't told
 */
public record InventorySnapshot(
        Instant observedAt,
        long generation,
        String tableSource,
        boolean ready,
        List<String> notReadyBecause,
        int minEvidence,
        List<Placement> placements,
        EvidenceView evidence,
        List<CatalogueEntry> catalogue,
        List<String> problems,
        CatalogueView.State catalogueCache,
        List<Standing> standings,
        List<Declared> declared,
        @JsonInclude(JsonInclude.Include.NON_NULL) Whereabouts whereabouts,
        List<Shown> shown) {

    /**
     * How one running instance did on the test cases of one specification.
     *
     * @param instance what answered
     * @param version  the version it says it is
     * @param spec     the specification, {@code pkg:amorphic/greeter@1.1}
     * @param cases    the address of its test cases
     * @param sent     how many there are, all of which it was sent
     * @param wrong    the ones it got wrong, by their ids
     */
    public record Shown(String instance, String version, String spec, String cases, Instant at, int sent, List<String> wrong) {

        public Shown {
            wrong = wrong == null ? List.of() : List.copyOf(wrong);
        }

        /** It meets the specification if it got every case right. */
        public boolean meets() {
            return sent > 0 && wrong.isEmpty();
        }
    }

    /**
     * Which specifications each running version has been shown to meet. The evidence belongs to an instance, so a version
     * meets one only if every instance of it that is running now does.
     */
    public Map<Address, Set<Address>> met() {
        Map<String, Set<String>> running = new LinkedHashMap<>();
        standings.stream().filter(s -> s.usable() && s.instance() != null)
                .forEach(s -> running.computeIfAbsent(s.version(), v -> new LinkedHashSet<>()).add(EvalRun.who(s.instance())));
        placements.stream().filter(p -> "local".equals(p.bindingType()))
                .forEach(p -> running.computeIfAbsent(p.address(), v -> new LinkedHashSet<>()).add(shown.stream()
                        .filter(s -> s.version().equals(p.address()) && TestCases.insideTheApp(s.instance()))
                        .map(Shown::instance).findFirst().orElse("inside the app")));
        Map<Address, Set<Address>> out = new LinkedHashMap<>();
        running.forEach((version, instances) -> {
            Map<String, Set<String>> by = shown.stream().filter(s -> s.meets() && s.version().equals(version))
                    .collect(Collectors.groupingBy(Shown::spec, LinkedHashMap::new,
                            Collectors.mapping(Shown::instance, Collectors.toSet())));
            by.forEach((spec, meeting) -> {
                if (meeting.containsAll(instances)) {
                    out.computeIfAbsent(Address.parse(version), v -> new LinkedHashSet<>()).add(Address.parse(spec));
                }
            });
        });
        return out;
    }

    /**
     * Where one version stands at one web address, or in one host, as the record has it ({@link Binding}).
     *
     * @param answers whether it answered as itself there in this look
     */
    public record Standing(String version, String where, Binding.State state, Instant since, String instance, String why,
            List<String> actions, boolean answers) {

        public Standing {
            actions = actions == null ? List.of() : List.copyOf(actions);
        }

        static Standing of(Binding b, boolean answers) {
            return new Standing(b.version().toString(), b.where(), b.state(), b.since(), b.instance(), b.why(),
                    b.actions().stream().map(dev.amorphic.expectation.Action::word).toList(), answers);
        }

        /** Whether it is there to be used: it is confirmed, and answered just now. */
        public boolean usable() {
            return answers && state == Binding.State.CONFIRMED;
        }
    }

    /**
     * One declared instance (spec 03, section 5).
     *
     * @param instance its address, {@code pkg:instance/<name>}
     * @param version  the version it is one of
     * @param where    the web address it is reached at, or null if it isn't reached across the network
     */
    public record Declared(String instance, String version, String where) {

        static Declared of(Instances.Declared d) {
            return new Declared(d.address().toString(), d.realises().toString(), d.handle());
        }
    }

    /**
     * Every web address {@code version} may be reached at ({@link Instances#addresses}). Those where it answers now come
     * first, and otherwise they are in the order they were declared.
     */
    public List<String> addresses(Catalogue.Version version) {
        Instances told = new Instances(declared.stream()
                .map(d -> new Instances.Declared(d.instance(), Address.parse(d.version()), d.where())).toList());
        Set<String> there = standings.stream()
                .filter(s -> s.usable() && s.version().equals(version.address().toString())).map(Standing::where)
                .collect(java.util.stream.Collectors.toSet());
        return told.addresses(version).stream()
                .sorted(java.util.Comparator.comparing(url -> !there.contains(Http.base(url)))).toList();
    }

    public InventorySnapshot(Instant observedAt, long generation, String tableSource, boolean ready,
            List<String> notReadyBecause, int minEvidence, List<Placement> placements, EvidenceView evidence,
            List<CatalogueEntry> catalogue, List<String> problems, CatalogueView.State catalogueCache,
            List<Standing> standings, List<Declared> declared, Whereabouts whereabouts) {
        this(observedAt, generation, tableSource, ready, notReadyBecause, minEvidence, placements, evidence, catalogue,
                problems, catalogueCache, standings, declared, whereabouts, List.of());
    }

    public InventorySnapshot(Instant observedAt, long generation, String tableSource, boolean ready,
            List<String> notReadyBecause, int minEvidence, List<Placement> placements, EvidenceView evidence,
            List<CatalogueEntry> catalogue, List<String> problems, CatalogueView.State catalogueCache,
            List<Standing> standings, List<Declared> declared) {
        this(observedAt, generation, tableSource, ready, notReadyBecause, minEvidence, placements, evidence, catalogue,
                problems, catalogueCache, standings, declared, null);
    }

    public InventorySnapshot(Instant observedAt, long generation, String tableSource, boolean ready,
            List<String> notReadyBecause, int minEvidence, List<Placement> placements, EvidenceView evidence,
            List<CatalogueEntry> catalogue, List<String> problems, CatalogueView.State catalogueCache,
            List<Standing> standings) {
        this(observedAt, generation, tableSource, ready, notReadyBecause, minEvidence, placements, evidence, catalogue,
                problems, catalogueCache, standings, List.of());
    }

    public InventorySnapshot(Instant observedAt, long generation, String tableSource, boolean ready,
            List<String> notReadyBecause, int minEvidence, List<Placement> placements, EvidenceView evidence,
            List<CatalogueEntry> catalogue, List<String> problems, CatalogueView.State catalogueCache) {
        this(observedAt, generation, tableSource, ready, notReadyBecause, minEvidence, placements, evidence, catalogue,
                problems, catalogueCache, List.of());
    }

    public InventorySnapshot(Instant observedAt, long generation, String tableSource, boolean ready,
            List<String> notReadyBecause, int minEvidence, List<Placement> placements, EvidenceView evidence,
            List<CatalogueEntry> catalogue, List<String> problems) {
        this(observedAt, generation, tableSource, ready, notReadyBecause, minEvidence, placements, evidence, catalogue,
                problems, null);
    }

    /**
     * One routed role: where it is bound, whether it answers {@code /health}, and who answers there ({@code /meta},
     * spec 03). {@code answered} is null when the observation didn't ask.
     */
    public record Placement(String capability, String role, String address, String bindingType, String url,
            Integer weight, HealthCheck health, MetaCheck answered) {

        public Placement(String capability, String role, String address, String bindingType, String url,
                Integer weight, HealthCheck health) {
            this(capability, role, address, bindingType, url, weight, health, null);
        }
    }

    /**
     * One catalogued version: the roles it plays in the address table, and, for tooling the table doesn't
     * route yet, where it is actually running. {@code from} names the catalogue it came from when that is not the one
     * read first (the workshop, by referral); null otherwise. {@code deprecated} is set if what it was built for is,
     * whatever else it has been shown to meet ({@link InventorySnapshot#met}).
     */
    public record CatalogueEntry(String capability, String kind, String address, List<String> locations,
            String withdrawn, String planned, List<String> routedAs, String runningAs, String from, Deprecated deprecated) {

        public CatalogueEntry(String capability, String kind, String address, List<String> locations,
                String withdrawn, String planned, List<String> routedAs, String runningAs, String from) {
            this(capability, kind, address, locations, withdrawn, planned, routedAs, runningAs, from, null);
        }

        public CatalogueEntry(String capability, String kind, String address, List<String> locations,
                String withdrawn, String planned, List<String> routedAs, String runningAs) {
            this(capability, kind, address, locations, withdrawn, planned, routedAs, runningAs, null);
        }
    }

    /** What is wrong with the specification that a version was built for, and the address of the one to use instead. */
    public record Deprecated(String why, String use) {}

    /**
     * The versions running now: what the table routes inside the app, each version that answered as itself wherever
     * it can be reached, whether or not the table points there, and tooling known to run where the table doesn't route it.
     * This is what the planner may use (only what is observed).
     */
    public Set<Address> available() {
        Set<Address> out = new LinkedHashSet<>();
        for (Placement p : placements) {
            if ("local".equals(p.bindingType())) {
                parse(p.address(), out);
            }
        }
        standings.stream().filter(Standing::usable).forEach(s -> parse(s.version(), out));
        for (CatalogueEntry e : catalogue) {
            if (e.runningAs() != null) {
                parse(e.address(), out);
            }
        }
        return out;
    }

    private static void parse(String address, Set<Address> into) {
        try {
            into.add(Address.parse(address));
        } catch (AddressException e) {
            // A bad routed address is already reported among the problems; it is simply not available.
        }
    }

    public InventorySnapshot {
        notReadyBecause = List.copyOf(notReadyBecause);
        placements = List.copyOf(placements);
        catalogue = List.copyOf(catalogue);
        problems = List.copyOf(problems);
        standings = standings == null ? List.of() : List.copyOf(standings);
        declared = declared == null ? List.of() : List.copyOf(declared);
        shown = shown == null ? List.of() : List.copyOf(shown);
    }
}
