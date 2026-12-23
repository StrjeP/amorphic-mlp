package dev.amorphic.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.PlanResult;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Planning from the system as it is: contracts from the catalogue, what is running from the inventory.
 * Neutral examples only (a kitchen).
 */
class PlanningTest {

    @TempDir
    static Path dir;

    static final String MIX = "pkg:amorphic/mix@1.0?lang=java";
    static final String PROVE = "pkg:amorphic/prove@1.0?lang=java";
    static final String BAKE = "pkg:amorphic/bake@1.0?lang=java";
    static final String OVEN_URL = "http://oven:8080";

    static final String KITCHEN = """
            capabilities:
              mix:
                kind: capability
                description: Mixes flour, water and yeast into dough.
                versions:
                  - address: pkg:amorphic/mix@1.0?lang=java
                    locations: [local]
                    contract:
                      request: pkg:schema/mix-request@1.0
                      requires: { flour: pkg:schema/flour@1.0, water: pkg:schema/water@1.0, yeast: pkg:schema/yeast@1.0 }
                      ensures: { dough: pkg:schema/dough@1.0 }
              prove:
                kind: capability
                description: Leaves dough to rise.
                versions:
                  - address: pkg:amorphic/prove@1.0?lang=java
                    locations: [local]
                    contract:
                      request: pkg:schema/prove-request@1.0
                      requires: { dough: pkg:schema/dough@1.0 }
                      ensures: { dough: pkg:schema/dough@1.0 is proved }
              bake:
                kind: capability
                description: Bakes proved dough.
                versions:
                  - address: pkg:amorphic/bake@1.0?lang=java
                    locations: [remote]
                    service: { name: oven, url: http://oven:8080 }
                    contract:
                      request: pkg:schema/bake-request@1.0
                      requires: { dough: pkg:schema/dough@1.0 is proved }
                      ensures: { bread: pkg:schema/bread@1.0 }
            """;

    static final Map<String, Clause> HAVE = Map.of("flour", Clause.parse("pkg:schema/flour@1.0"),
            "water", Clause.parse("pkg:schema/water@1.0"), "yeast", Clause.parse("pkg:schema/yeast@1.0"));
    static final Set<Clause> WANT = Set.of(Clause.parse("pkg:schema/bread@1.0"));

    static Catalogue catalogue() throws Exception {
        return Catalogue.fromTree(new ObjectMapper(new YAMLFactory()).readTree(KITCHEN), "kitchen");
    }

    static RoutingView.Role role(String capability, String address, String type, String url) {
        return new RoutingView.Role(capability, "serve", address, type, url, null);
    }

    static Planning.Answer plan(Sources.Health health) throws Exception {
        Catalogue catalogue = catalogue();
        var view = new CatalogueView(catalogue, new CatalogueView.State("pkg:amorphic/catalogue@0.1?lang=java",
                "7", "in-process", false, null, null, null, null));
        var table = new RoutingView(3, "kitchen.yaml", List.of(role("mix", MIX, "local", null),
                role("prove", PROVE, "local", null), role("bake", BAKE, "remote", OVEN_URL)));
        var inventory = new ObservedInventory(() -> table, () -> new EvidenceView(3, List.of(), List.of()), health,
                ObservedInventoryTest.asRouted(table), () -> view, 0, Clock.systemUTC(), Map.of(),
                dir.resolve(java.util.UUID.randomUUID() + ".jsonl"));
        return Planning.plan("bread", inventory, () -> view, HAVE, WANT, Duration.ofSeconds(2));
    }

    @Test
    void plansOverWhatIsCataloguedAndRunning() throws Exception {
        var answer = (Planning.Planned) plan(ObservedInventoryTest.up(OVEN_URL));

        var found = (PlanResult.Found) answer.result();
        assertThat(found.plan().addresses()).containsExactly(MIX, PROVE, BAKE);
        assertThat(found.plan().catalogueChangeNumber()).isEqualTo("7");
        assertThat(found.plan().address().toString()).startsWith("pkg:plan/bread?hash=");
        assertThat(found.plan().faults(answer.problem())).isEmpty();
    }

    @Test
    void anOvenThatDoesNotAnswerHealthIsNotUsedAndTheAnswerSaysWhatWouldHelp() throws Exception {
        var answer = (Planning.Planned) plan(ObservedInventoryTest.up());

        var none = (PlanResult.NoPlan) answer.result();
        assertThat(answer.problem().available()).extracting(Object::toString).containsExactlyInAnyOrder(MIX, PROVE);
        assertThat(none.unreachable()).containsExactly(Clause.parse("pkg:schema/bread@1.0"));
        assertThat(none.wouldHelp()).extracting(Object::toString).containsExactly(BAKE);
    }

    @Test
    void anInventoryThatCannotObserveGivesNoPlan() throws Exception {
        Catalogue catalogue = catalogue();
        Inventory broken = timeout -> new Inventory.Unavailable("cannot read the live address table: refused");
        var answer = Planning.plan("bread", broken, () -> CatalogueView.unknown(catalogue), HAVE, WANT, Duration.ofSeconds(1));
        assertThat(answer).isEqualTo(new Planning.Unobserved("cannot read the live address table: refused"));
    }
}
