package dev.amorphic.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.expectation.Action;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The same oven is lost in two places, and the catalogue's two templates handle it in two ways (spec 07, section 5). */
class TemplatesTest {

    static final Address BAKE = Address.parse("pkg:kitchen/bake@1.0");
    static final Address NEXT = Address.parse("pkg:kitchen/bake@1.1");
    static final String OWN_ROOM = "http://oven";
    static final String INSIDE = "the kitchen";

    @TempDir
    Path dir;

    Catalogue known;
    Bindings kitchen;

    static Instant at(long seconds) {
        return Instant.parse("2026-12-23T09:00:00Z").plusSeconds(seconds);
    }

    static Catalogue catalogue(String more) {
        return CatalogueLog.parse("""
                changes:
                  - entry: pkg:kitchen/bake
                    about: { kind: capability, description: Bakes. }
                  - entry: pkg:kitchen/bake@1.0
                    placement: { locations: [remote, local] }
                """ + more, Path.of("."), "the kitchen's").fold(Address.parse("pkg:catalogue/kitchen")).catalogue();
    }

    @BeforeEach
    void openTheKitchen() {
        known = catalogue("");
        kitchen = new Bindings(dir.resolve("bindings.jsonl"), new Templates(() -> known));
    }

    Binding binding(String where, long seconds) {
        return kitchen.binding(BAKE, where, at(seconds)).orElseThrow();
    }

    @Test
    void theSameLossIsHandledInTwoWaysByTwoTemplates() {
        for (String where : new String[] {OWN_ROOM, INSIDE}) {
            kitchen.answered(where, BAKE, "oven-1", "look", at(0));
            kitchen.silent(where, "no answer", "look", at(10));
        }

        assertThat(binding(OWN_ROOM, 25).state()).isEqualTo(Binding.State.LOST);
        assertThat(binding(INSIDE, 25).state()).isEqualTo(Binding.State.FAILED);
        assertThat(binding(INSIDE, 25).actions()).containsExactly(Action.TELL_OWNERS, Action.HAND_TO_PERSON);

        assertThat(binding(OWN_ROOM, 70).state()).isEqualTo(Binding.State.FAILED);
        assertThat(binding(OWN_ROOM, 70).actions()).containsExactly(Action.TRY_AGAIN, Action.TELL_OWNERS);
    }

    /** What is made from a recipe is no version of anything, so it is the recipe that says how long it may take. */
    @Test
    void whatIsMadeFromARecipeHasTheTemplateItsRecipeNames() {
        var copy = CatalogueLog.parse("""
                changes:
                  - entry: pkg:template/slow
                    about: { description: Something slow. }
                    starting: { quality: [healthy], deadline: { chase: PT1M, give-up: PT1H }, unhappy: [tell-owners] }
                    coming-back: { quality: [healthy], deadline: { chase: PT1M, give-up: PT2H }, unhappy: [tell-owners] }
                  - entry: pkg:kitchen/bake
                    about: { kind: capability, description: Bakes. }
                  - entry: pkg:kitchen/bake@1.0
                    placement: { locations: [remote, local] }
                  - entry: pkg:recipe/supper@1.0
                    about: { description: Supper., owner: cook }
                    needs: { parts: { bake: { is: pkg:kitchen/bake@1.0 } }, room: { memory: 64 MB, processors: 0.1 } }
                    template: { name: pkg:template/slow }
                """, Path.of("."), "the kitchen's").fold(Address.parse("pkg:catalogue/kitchen"));
        Address supper = Address.parse("pkg:recipe/supper@1.0");
        var terms = new Templates(copy::catalogue, copy::recipesOfParts);

        assertThat(terms.apply(OWN_ROOM, supper).starting().json().toString()).contains("PT1H");
        assertThat(terms.apply(OWN_ROOM, BAKE).starting().json().toString()).doesNotContain("PT1H");
        assertThat(new Templates(copy::catalogue).apply(OWN_ROOM, supper).starting().json().toString()).doesNotContain("PT1H");
    }

    @Test
    void itIsTriedAgainUpToTheLimitAndThenAPersonHasIt() {
        kitchen.started(OWN_ROOM, BAKE, "Sam", at(0));
        assertThat(binding(OWN_ROOM, 180).actions()).containsExactly(Action.TRY_AGAIN, Action.TELL_OWNERS);

        kitchen.started(OWN_ROOM, BAKE, "Sam", at(200));
        assertThat(binding(OWN_ROOM, 201).state()).isEqualTo(Binding.State.EXPECTED);
        assertThat(binding(OWN_ROOM, 201).why()).isEqualTo("it is being deployed, tried again once");
        assertThat(binding(OWN_ROOM, 380).actions()).containsExactly(Action.TRY_AGAIN, Action.TELL_OWNERS);

        kitchen.started(OWN_ROOM, BAKE, "Sam", at(400));
        assertThat(binding(OWN_ROOM, 580).actions())
                .containsExactly(Action.TELL_OWNERS, Action.FALL_BACK, Action.HAND_TO_PERSON);
        assertThat(binding(OWN_ROOM, 580).why())
                .isEqualTo("it didn't answer as itself within 3 minutes of being deployed, tried again 2 times");
    }

    @Test
    void triesAfterALossCountTooAndAnsweringEndsTheCount() {
        kitchen.answered(OWN_ROOM, BAKE, "oven-1", "look", at(0));
        kitchen.silent(OWN_ROOM, "no answer", "look", at(10));
        kitchen.started(OWN_ROOM, BAKE, "Sam", at(80));
        kitchen.started(OWN_ROOM, BAKE, "Sam", at(300));
        assertThat(binding(OWN_ROOM, 480).actions()).doesNotContain(Action.TRY_AGAIN).contains(Action.HAND_TO_PERSON);

        kitchen.answered(OWN_ROOM, BAKE, "oven-2", "look", at(500));
        assertThat(binding(OWN_ROOM, 501).why()).isEqualTo("it answers as itself, tried again 2 times");
        kitchen.silent(OWN_ROOM, "no answer", "look", at(510));
        assertThat(binding(OWN_ROOM, 570).actions()).contains(Action.TRY_AGAIN);
    }

    @Test
    void goingBackAfterADeploymentThatFailedIsAFirstTry() {
        kitchen.answered(OWN_ROOM, BAKE, "oven-1", "look", at(0));
        kitchen.started(OWN_ROOM, NEXT, "Sam", at(10));
        kitchen.silent(OWN_ROOM, "no answer", "look", at(20));
        kitchen.started(OWN_ROOM, BAKE, "Sam", at(200));

        assertThat(binding(OWN_ROOM, 380).why()).isEqualTo("it didn't answer as itself within 3 minutes of being deployed");
    }

    @Test
    void aChangedTemplateIsForTheNextDeployment() {
        kitchen.started(OWN_ROOM, BAKE, "Sam", at(0));
        known = catalogue("""
                  - entry: pkg:template/container-service
                    starting: { quality: [healthy], deadline: { chase: PT5M, give-up: PT9M }, unhappy: [tell-owners] }
                """);

        assertThat(binding(OWN_ROOM, 180).state()).isEqualTo(Binding.State.FAILED);
        kitchen.started(OWN_ROOM, BAKE, "Sam", at(200));
        assertThat(binding(OWN_ROOM, 400).state()).isEqualTo(Binding.State.EXPECTED);
    }

    @Test
    void aTemplateThatCantBeUsedSaysWhich() {
        known = catalogue("""
                  - entry: pkg:template/container-service
                    about: { description: Nothing is for what runs on its own any more. }
                """);

        assertThatThrownBy(() -> kitchen.started(OWN_ROOM, BAKE, "Sam", at(0)))
                .hasMessageContaining("no template for what runs remote");
        assertThat(kitchen.all(at(1))).isEmpty();
    }
}
