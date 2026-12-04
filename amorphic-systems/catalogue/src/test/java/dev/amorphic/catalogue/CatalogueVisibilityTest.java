package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Resolution;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.addressing.Visibility.Use;
import java.io.IOException;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Visibility on catalogued versions and outcomes: by stage and by caller. Neutral examples only. */
class CatalogueVisibilityTest {

    static final String GREETERS = """
            capabilities:
              greeter:
                kind: capability
                description: Says hello.
                versions:
                  - address: pkg:amorphic/greeter@1.0
                    locations: [local]
                  - address: pkg:amorphic/greeter@1.1
                    locations: [local]
                    visibility: { stage: canary, callers: [front-desk] }
                  - address: pkg:amorphic/greeter@1.2
                    locations: [local]
                    visibility: { stage: shadow }
            outcomes:
              - address: pkg:outcome/welcome@1.0
                input: pkg:schema/text@1.0
                steps:
                  - { name: greet, capability: pkg:amorphic/greeter@1.*, schema: pkg:schema/text@1.0 }
              - address: pkg:outcome/welcome@1.1
                input: pkg:schema/text@1.0
                visibility: { stage: private, callers: [planner] }
                steps:
                  - { name: greet, capability: pkg:amorphic/greeter@1.*, schema: pkg:schema/text@1.0 }
            """;

    static Catalogue read(String yaml) throws IOException {
        return Catalogue.fromTree(new ObjectMapper(new YAMLFactory()).readTree(yaml), "test");
    }

    static String chosen(Catalogue c, String caller, Use use) {
        Resolution<Catalogue.Version> r = c.resolve(Address.parse("pkg:amorphic/greeter@1.*"), v -> true, caller, use);
        return r.chosen().map(v -> v.address().toString()).orElse("none");
    }

    @Test
    void aVersionThatSaysNothingIsForEveryone() throws IOException {
        Catalogue c = read(GREETERS);
        assertThat(c.find("greeter", Address.parse("pkg:amorphic/greeter@1.0")).orElseThrow().visibility())
                .isEqualTo(Visibility.EVERYONE);
        assertThat(c.find("greeter", Address.parse("pkg:amorphic/greeter@1.1")).orElseThrow().visibility())
                .isEqualTo(new Visibility(Visibility.Stage.CANARY, Set.of("front-desk")));
    }

    @Test
    void resolvingHonoursStageAndCaller() throws IOException {
        Catalogue c = read(GREETERS);
        assertThat(c.resolve(Address.parse("pkg:amorphic/greeter@1.*")).chosen().orElseThrow().address())
                .hasToString("pkg:amorphic/greeter@1.0");
        assertThat(chosen(c, "front-desk", Use.CANARY)).isEqualTo("pkg:amorphic/greeter@1.1");
        assertThat(chosen(c, "back-office", Use.CANARY)).isEqualTo("pkg:amorphic/greeter@1.0");
        assertThat(chosen(c, null, Use.SHADOW)).isEqualTo("pkg:amorphic/greeter@1.2");
    }

    @Test
    void anOutcomeCarriesItsVisibility() throws IOException {
        Catalogue c = read(GREETERS);
        assertThat(c.outcomes()).extracting(r -> r.visibility().toString())
                .containsExactly("everyone", "private to planner");
    }

    @Test
    void aBadVisibilityFailsTheLoad() {
        assertThatThrownBy(() -> read(GREETERS.replace("stage: shadow", "stage: sometimes")))
                .hasStackTraceContaining("visibility stage 'sometimes' is not known");
        assertThatThrownBy(() -> read(GREETERS.replace("{ stage: shadow }", "{ stage: private }")))
                .hasStackTraceContaining("must name the callers");
        assertThatThrownBy(() -> read(GREETERS.replace("{ stage: shadow }", "{ stage: shadow, who: [x] }")))
                .hasStackTraceContaining("a visibility has a stage and callers, not 'who'");
    }
}
