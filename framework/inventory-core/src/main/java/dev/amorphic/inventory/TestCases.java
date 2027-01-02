package dev.amorphic.inventory;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.expectation.EvalRun;
import dev.amorphic.expectation.EvalRunLog;
import dev.amorphic.expectation.EvalSet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Whether what is running meets each specification of what it does (spec 05, section 54). A build meets one by getting all of
 * its test cases right, whatever version it was built for and whoever built it. Agreeing with another build isn't enough,
 * since both could be wrong.
 *
 * <p>This says which cases still have to be sent, and what the runs so far show. Sending them is for whoever knows how to
 * call the versions.
 */
public final class TestCases {

    private TestCases() {}

    /**
     * Cases to send to one running instance.
     *
     * @param where its web address, or null if it runs inside the app
     */
    public record Due(Address version, String where, EvalSet cases) {}

    /** Something that is running now. {@code instance} is null inside the app, and {@code since} too. */
    private record Running(Address version, String where, String instance, Instant since) {

        /** A run counts if this instance made it, and if it has been there ever since. */
        boolean made(EvalRunLog.Entry e) {
            if (!e.run().realises().equals(version)) {
                return false;
            }
            return instance == null ? insideTheApp(e.run().instance())
                    : e.run().instance().equals(instance) && !e.at().isBefore(since);
        }
    }

    /**
     * What still has to be sent: the cases of every specification of what each running version does, unless the snapshot has
     * the result already.
     */
    public static List<Due> due(Catalogue catalogue, InventorySnapshot snapshot) {
        List<Due> out = new ArrayList<>();
        for (Running r : running(snapshot.standings(), snapshot.placements())) {
            for (Catalogue.Spec spec : specs(catalogue, r.version())) {
                boolean done = snapshot.shown().stream().anyMatch(s -> s.version().equals(r.version().toString())
                        && s.spec().equals(spec.address().toString())
                        && (r.instance() == null ? insideTheApp(s.instance()) : s.instance().equals(r.instance())));
                if (!done) {
                    out.add(new Due(r.version(), r.where(), EvalSet.read(spec.cases())));
                }
            }
        }
        return out;
    }

    /** What {@code runs} show of what is running now. */
    static List<InventorySnapshot.Shown> shown(Catalogue catalogue, List<InventorySnapshot.Standing> standings,
            List<InventorySnapshot.Placement> placements, List<EvalRunLog.Entry> runs) {
        List<InventorySnapshot.Shown> out = new ArrayList<>();
        for (Running r : running(standings, placements)) {
            for (Catalogue.Spec spec : specs(catalogue, r.version())) {
                Address cases = Address.parse(spec.cases().path("address").asText());
                Optional<EvalRunLog.Entry> last = runs.stream()
                        .filter(e -> e.run().evalSet().equals(cases) && r.made(e)).reduce((a, b) -> b);
                last.ifPresent(e -> out.add(new InventorySnapshot.Shown(e.run().instance(), r.version().toString(),
                        spec.address().toString(), cases.toString(), e.at(), e.run().cases().size(),
                        e.run().cases().stream().filter(c -> c.result() != EvalRun.Result.RIGHT).map(EvalRun.Case::id)
                                .toList())));
            }
        }
        return out;
    }

    /** A part of something that runs has its host in its address. */
    static boolean insideTheApp(String instance) {
        return Instance.name(instance).qualifier(Instance.HOST).isPresent();
    }

    /** Whether this is about the very specification that the version says it was built for. */
    static boolean builtFor(InventorySnapshot.Shown s) {
        return CatalogueLog.bare(Address.parse(s.version())).toString().equals(s.spec());
    }

    static String fault(InventorySnapshot.Shown s) {
        return s.version() + " doesn't meet the version it was built for: it got " + s.wrong().size() + " of the " + s.sent()
                + " test cases of " + s.spec() + " wrong (" + String.join(", ", s.wrong()) + ")";
    }

    private static List<Running> running(List<InventorySnapshot.Standing> standings,
            List<InventorySnapshot.Placement> placements) {
        List<Running> out = new ArrayList<>();
        standings.stream().filter(s -> s.usable() && s.instance() != null).forEach(s -> out.add(
                new Running(Address.parse(s.version()), s.where(), EvalRun.who(s.instance()), s.since())));
        placements.stream().filter(p -> "local".equals(p.bindingType())).map(InventorySnapshot.Placement::address).distinct()
                .forEach(a -> version(a).ifPresent(v -> out.add(new Running(v, null, null, null))));
        return out;
    }

    /** A routed address that can't be read is a problem of its own, which the inventory reports. */
    private static Optional<Address> version(String address) {
        try {
            return Optional.of(Address.parse(address)).filter(Address::isPinned);
        } catch (dev.amorphic.addressing.AddressException e) {
            return Optional.empty();
        }
    }

    /** The specifications of what {@code version} does that have cases, and that something may still be built for. */
    private static List<Catalogue.Spec> specs(Catalogue catalogue, Address version) {
        Catalogue.Capability c = catalogue.capabilities().get(version.name());
        return c == null ? List.of() : c.specs().stream().filter(s -> s.cases() != null && !s.isWithdrawn())
                .filter(s -> s.address().kind().equals(version.kind()))
                .sorted(java.util.Comparator.comparing(s -> s.address().version().orElseThrow())).toList();
    }
}
