package dev.amorphic.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueLog;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** One version may be in several places, since each instance says where it is (spec 10, section 3). */
class SeveralInstancesTest {

    static final Address LASAGNE = Address.parse("pkg:kitchen/lasagne@1.0");
    static final Address NEXT = Address.parse("pkg:kitchen/lasagne@1.1");
    static final Address INSIDE = Address.parse("pkg:kitchen/lasagne@0.9");
    static final String LONDON = "http://london";
    static final String PARIS = "http://paris";
    static final String WRITTEN = "http://written-in-the-book";

    static final Catalogue BOOK = CatalogueLog.parse("""
            changes:
              - entry: pkg:kitchen/lasagne
                about: { kind: capability, description: Makes lasagne. }
              - entry: pkg:kitchen/lasagne@0.9
                placement: { locations: [local] }
              - entry: pkg:kitchen/lasagne@1.0
                placement: { locations: [remote], service: { name: lasagne, url: "http://written-in-the-book" } }
              - entry: pkg:kitchen/lasagne@1.1
                placement: { locations: [remote] }
                lifecycle: { planned: next spring }
            """, Path.of("."), "the restaurant's").fold(Address.parse("pkg:catalogue/restaurant")).catalogue();

    @TempDir
    Path dir;
    /** The kitchens that answer now, and what each makes. */
    final Map<String, Address> open = new ConcurrentHashMap<>();
    /** Everywhere that was asked. */
    final Set<String> asked = ConcurrentHashMap.newKeySet();
    Supplier<Instances> declared = () -> Instances.NONE;
    ObservedInventory inventory;

    static Instances.Declared instance(String name, Address version, String where) {
        return new Instances.Declared("pkg:instance/" + name, version, where);
    }

    static Instances of(Instances.Declared... all) {
        return new Instances(Arrays.asList(all));
    }

    static Catalogue.Version version(Address address) {
        return BOOK.versions("lasagne").stream().filter(v -> v.address().equals(address)).findFirst().orElseThrow();
    }

    Inventory.Result look() {
        if (inventory == null) {
            var table = new RoutingView(1, "restaurant.yaml", new ArrayList<>());
            inventory = new ObservedInventory(() -> table, () -> new EvidenceView(1, List.of(), List.of()), (url, t) -> {
                asked.add(url);
                return open.containsKey(url) ? new HealthCheck(HealthCheck.Status.UP, url, 1L, "200")
                        : new HealthCheck(HealthCheck.Status.DOWN, url, null, "no answer");
            }, (url, t) -> open.containsKey(url) ? MetaCheck.answered("at-" + url.substring(7), open.get(url).toString())
                    : MetaCheck.noAnswer("no answer"), () -> CatalogueView.unknown(BOOK), () -> declared.get(), 0,
                    Clock.systemUTC(), Map.of(), dir.resolve("bindings.jsonl"));
        }
        return inventory.observe(Duration.ofSeconds(3));
    }

    InventorySnapshot seen() {
        return ((Inventory.Observed) look()).snapshot();
    }

    @Test
    void theSameVersionInTwoPlacesIsOneVersionWithTwoInstances() {
        declared = () -> of(instance("london", LASAGNE, LONDON), instance("paris", LASAGNE, PARIS));
        open.put(LONDON, LASAGNE);
        open.put(PARIS, LASAGNE);
        InventorySnapshot seen = seen();

        assertThat(seen.available()).containsExactly(LASAGNE);
        assertThat(seen.standings()).extracting(InventorySnapshot.Standing::where, InventorySnapshot.Standing::instance)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple(LONDON, "at-london"),
                        org.assertj.core.groups.Tuple.tuple(PARIS, "at-paris"));
    }

    @Test
    void oneCanStopWhileTheOtherGoesOn() {
        declared = () -> of(instance("london", LASAGNE, LONDON), instance("paris", LASAGNE, PARIS));
        open.put(LONDON, LASAGNE);
        open.put(PARIS, LASAGNE);
        seen();
        open.remove(LONDON);
        InventorySnapshot seen = seen();

        assertThat(seen.available()).containsExactly(LASAGNE);
        assertThat(seen.standings()).filteredOn(s -> !s.usable()).singleElement()
                .satisfies(s -> assertThat(s.where()).isEqualTo(LONDON));
        assertThat(seen.addresses(version(LASAGNE))).containsExactly(PARIS, LONDON);
    }

    @Test
    void aPlaceWhereAnotherVersionAnswersDoesntComeFirst() {
        declared = () -> of(instance("london", LASAGNE, LONDON), instance("paris", LASAGNE, PARIS));
        open.put(LONDON, INSIDE);
        open.put(PARIS, LASAGNE);

        assertThat(seen().addresses(version(LASAGNE))).containsExactly(PARIS, LONDON);
    }

    @Test
    void theAddressInTheVersionsEntryIsOnlyForAVersionWithNoneDeclared() {
        seen();
        assertThat(asked).containsExactly(WRITTEN);
        assertThat(seen().addresses(version(LASAGNE))).containsExactly(WRITTEN);

        asked.clear();
        declared = () -> of(instance("paris", LASAGNE, PARIS));
        seen();
        assertThat(asked).containsExactly(PARIS);
    }

    @Test
    void anInstanceDeclaredLaterIsFoundAtTheNextLook() {
        seen();
        declared = () -> of(instance("paris", LASAGNE, PARIS));
        open.put(PARIS, LASAGNE);
        assertThat(seen().available()).containsExactly(LASAGNE);
    }

    @Test
    void nobodyLooksForWhatIsntBuiltOrOnlyRunsInside() {
        declared = () -> of(instance("next", NEXT, PARIS), instance("inside", INSIDE, LONDON), instance("lasagne", LASAGNE, null));
        seen();
        assertThat(asked).containsExactly(WRITTEN);
        assertThat(declared.get().addresses(version(INSIDE))).isEmpty();
    }

    @Test
    void addressesAreGivenOnceInTheOrderTheyWereDeclared() {
        Instances all = of(instance("b", LASAGNE, PARIS), instance("a", LASAGNE, LONDON), instance("c", LASAGNE, PARIS),
                instance("other", NEXT, "http://elsewhere"));
        assertThat(all.addresses(version(LASAGNE))).containsExactly(PARIS, LONDON);
        assertThat(Instances.NONE.addresses(version(NEXT))).isEmpty();
    }

    @Test
    void ifTheDeclarationsCantBeReadItSaysSo() {
        declared = () -> {
            throw new IllegalArgumentException("instances.yaml has no 'instances' list");
        };
        assertThat(look()).isEqualTo(new Inventory.Unavailable(
                "cannot read the declared instances: instances.yaml has no 'instances' list"));
    }

    @Test
    void whatWasDeclaredTravelsWithTheRest() throws Exception {
        declared = () -> of(instance("paris", LASAGNE, PARIS), instance("inside", INSIDE, null));
        InventorySnapshot seen = seen();
        InventorySnapshot read = Json.MAPPER.readValue(Json.MAPPER.writeValueAsString(seen), InventorySnapshot.class);

        assertThat(read.declared()).isEqualTo(seen.declared()).containsExactly(
                new InventorySnapshot.Declared("pkg:instance/paris", LASAGNE.toString(), PARIS),
                new InventorySnapshot.Declared("pkg:instance/inside", INSIDE.toString(), null));
        assertThat(read.addresses(version(LASAGNE))).containsExactly(PARIS);
    }
}
