package dev.amorphic.concierge;

import static dev.amorphic.concierge.Kitchen.CELLAR;
import static dev.amorphic.concierge.Kitchen.CORNER;
import static dev.amorphic.concierge.Kitchen.ELECTRIC;
import static dev.amorphic.concierge.Kitchen.GAS;
import static dev.amorphic.concierge.Kitchen.NEW;
import static dev.amorphic.concierge.Kitchen.WALL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.concierge.Answer.CannotTell;
import dev.amorphic.concierge.Answer.Directions;
import dev.amorphic.concierge.Answer.NoMatch;
import dev.amorphic.concierge.Answer.Reason;
import dev.amorphic.concierge.Answer.RuledOut;
import dev.amorphic.inventory.Binding;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Each rule of spec 07, section 4, and what the directions hold. */
class ConciergeTest {

    static final String BAKE = "pkg:kitchen/bake";

    @TempDir
    Path dir;
    Kitchen kitchen;

    @BeforeEach
    void openTheKitchen() {
        kitchen = new Kitchen(dir.resolve("asked.jsonl"));
    }

    /** The gas oven has been replaced by an electric one, and still runs in the cellar. */
    Kitchen usual() {
        return kitchen.knows(GAS).knows(ELECTRIC).runs(GAS, CELLAR).runs(ELECTRIC, WALL)
                .table("serve", ELECTRIC, WALL).hasServed(GAS, CELLAR);
    }

    static Directions directions(Answer a) {
        assertThat(a).isInstanceOf(Directions.class);
        return (Directions) a;
    }

    static NoMatch no(Answer a) {
        assertThat(a).isInstanceOf(NoMatch.class);
        return (NoMatch) a;
    }

    static RuledOut only(List<RuledOut> others) {
        assertThat(others).hasSize(1);
        return others.getFirst();
    }

    @Test
    void theBestIsTheOneServingNowEvenIfAHigherOneHasServedBefore() {
        kitchen.knows(NEW).runs(NEW, CORNER).hasServed(NEW, CORNER);
        Directions d = directions(usual().ask(BAKE));

        assertThat(d.version()).hasToString(ELECTRIC);
        assertThat(d.where()).isEqualTo(WALL);
        assertThat(d.instance()).isEqualTo("oven-at-wall");
        assertThat(d.why()).isEqualTo("it is the one serving now");
        assertThat(d.lookedAt()).isEqualTo(Kitchen.NOW);
        assertThat(d.others()).extracting(RuledOut::reason).containsOnly(Reason.ANOTHER_IS_BETTER);
    }

    @Test
    void anOldOneIsAGoodAnswerToTheRightQuestion() {
        for (String wanted : List.of(BAKE + "?oven=gas", BAKE + "@1.0", GAS)) {
            Directions d = directions(usual().ask(wanted));
            assertThat(d.version()).hasToString(GAS);
            assertThat(d.where()).isEqualTo(CELLAR);
            assertThat(d.why()).isEqualTo("it is the only one running that meets the request");
            openTheKitchen();
        }
    }

    @Test
    void oneThatHasServedIsNotOnTrialThoughItIsNowOnlyAShadow() {
        assertThat(directions(usual().table("shadow", GAS, CELLAR).ask(BAKE + "?oven=gas")).version()).hasToString(GAS);
    }

    @Test
    void whenTheServingOneDoesntFitItIsTheHighestThatDoes() {
        kitchen.knows("pkg:kitchen/bake@0.9?oven=gas").runs("pkg:kitchen/bake@0.9?oven=gas", CORNER)
                .hasServed("pkg:kitchen/bake@0.9?oven=gas", CORNER);
        Directions d = directions(usual().ask(BAKE + "?oven=gas"));

        assertThat(d.version()).hasToString(GAS);
        assertThat(d.why()).isEqualTo("it is the highest version running that meets the request");
    }

    @Test
    void oneOnTrialIsNotOfferedEvenWhenAskedForExactly() {
        usual().knows(NEW).runs(NEW, CORNER).table("canary", NEW, CORNER);

        RuledOut out = no(kitchen.ask(NEW)).others().stream().filter(o -> o.version().toString().equals(NEW)).findFirst()
                .orElseThrow();
        assertThat(out.reason()).isEqualTo(Reason.NEVER_SERVED);
        assertThat(out.why()).isEqualTo("is on trial, as the canary");
    }

    @Test
    void oneThatRunsBeforeTheTableMentionsItIsNotOfferedEither() {
        assertThat(only(no(kitchen.knows(NEW).runs(NEW, CORNER).ask(BAKE)).others()).why())
                .isEqualTo("is running, but has never been put into use");
    }

    @Test
    void theSameVersionOnTrialSomewhereElseIsNotWhereTheCallerIsSent() {
        kitchen.knows(ELECTRIC).table("shadow", ELECTRIC, null).table("serve", ELECTRIC, WALL + "/").runs(ELECTRIC, WALL);
        assertThat(directions(kitchen.ask(BAKE)).where()).isEqualTo(WALL);

        openTheKitchen();
        kitchen.knows(ELECTRIC).table("shadow", ELECTRIC, null).table("serve", ELECTRIC, WALL).hasServed(ELECTRIC, WALL)
                .stands(ELECTRIC, WALL, Binding.State.LOST, "no answer");
        assertThat(only(no(kitchen.ask(BAKE)).others()).why()).isEqualTo("is on trial, as the shadow");
    }

    @Test
    void oneInsideTheProgramHasNoAddressToGoTo() {
        Directions d = directions(kitchen.knows(ELECTRIC).table("serve", ELECTRIC, null).ask(BAKE));
        assertThat(d.where()).isNull();
        assertThat(d.why()).isEqualTo("it is the one serving now");

        openTheKitchen();
        assertThat(directions(kitchen.knows(ELECTRIC).alwaysInside(ELECTRIC).ask(BAKE)).where()).isNull();
    }

    @Test
    void onlyWhatIsConfirmedIsOfferedAndANoSaysWhatBecameOfIt() {
        kitchen.knows(GAS).table("serve", GAS, CELLAR).stands(GAS, CELLAR, Binding.State.ENDED,
                "stopped on purpose: it is being cleaned");
        RuledOut out = only(no(kitchen.ask(BAKE)).others());

        assertThat(out.reason()).isEqualTo(Reason.NOT_RUNNING);
        assertThat(out.why()).isEqualTo("isn't running: stopped on purpose: it is being cleaned");

        openTheKitchen();
        assertThat(only(no(kitchen.knows(GAS).ask(BAKE)).others()).why()).isEqualTo("isn't running");
        openTheKitchen();
        assertThat(only(no(kitchen.knows(GAS).stands(GAS, CELLAR, Binding.State.EXPECTED, "x").ask(BAKE)).others()).why())
                .isEqualTo("isn't running: it is still being deployed");
    }

    @Test
    void aWithdrawnOneIsOnlyForWhoeverAsksForExactlyThat() {
        kitchen.knows(GAS, "lifecycle: { withdrawn: it burns the crust }").runs(GAS, CELLAR).hasServed(GAS, CELLAR);

        assertThat(only(no(kitchen.ask(BAKE + "@1.*")).others()).why()).isEqualTo("was withdrawn: it burns the crust");
        Directions d = directions(kitchen.ask(BAKE + "@1.0"));
        assertThat(d.version()).hasToString(GAS);
        assertThat(d.warnings()).containsExactly(GAS + " was withdrawn: it burns the crust");
    }

    static final String TOO_VAGUE = """
            - entry: pkg:kitchen/bake@1.3
              spec: { description: Golden bread. }
            - entry: pkg:kitchen/bake@1.2
              spec: { description: Bread. }
              lifecycle: { deprecated: { why: It doesn't say how brown., use: pkg:kitchen/bake@1.3 } }
            """;

    @Test
    void aDeprecatedOneIsSecondBestAndComesWithAWarning() {
        kitchen.knows(NEW).knows(ELECTRIC).says(TOO_VAGUE).runs(NEW, CELLAR).runs(ELECTRIC, WALL)
                .hasServed(NEW, CELLAR).hasServed(ELECTRIC, WALL);

        Directions better = directions(kitchen.ask(BAKE));
        assertThat(better.version()).hasToString(ELECTRIC);
        assertThat(better.warnings()).isEmpty();
        assertThat(directions(kitchen.ask(BAKE + "@1.2")).warnings()).containsExactly(NEW + " was built for version 1.2, which"
                + " is deprecated: It doesn't say how brown. Use version 1.3 instead.");
    }

    /** What was wrong with the version it was built for isn't wrong with this oven, so there is nothing to warn about. */
    @Test
    void oneThatAlsoMeetsTheVersionToUseInsteadIsNotSecondBest() {
        kitchen.knows(NEW).knows(ELECTRIC).says(TOO_VAGUE).runs(NEW, CELLAR).hasServed(NEW, CELLAR)
                .meets(NEW, CELLAR, BAKE + "@1.3");

        Directions d = directions(kitchen.ask(BAKE + "@1.2"));
        assertThat(d.version()).hasToString(NEW);
        assertThat(d.warnings()).isEmpty();
        // It is still a 1.2, for somebody who asks for exactly 1.3.
        no(kitchen.ask(BAKE + "@1.3"));
    }

    @Test
    void aDeprecatedOneThatServesCarriesOn() {
        kitchen.knows(NEW).knows(ELECTRIC).says(TOO_VAGUE).runs(NEW, CELLAR).runs(ELECTRIC, WALL)
                .table("serve", NEW, CELLAR).hasServed(ELECTRIC, WALL);

        Directions d = directions(kitchen.ask(BAKE));
        assertThat(d.version()).hasToString(NEW);
        assertThat(d.warnings()).hasSize(1);
    }

    @Test
    void aCallerGetsOnlyWhatItMayHave() {
        kitchen.knows(GAS, "visibility: { stage: private, callers: [baker] }").runs(GAS, CELLAR).table("serve", GAS, CELLAR);

        assertThat(directions(kitchen.ask(BAKE, "baker")).version()).hasToString(GAS);
        assertThat(only(no(kitchen.ask(BAKE, "waiter")).others()).why())
                .isEqualTo("is marked 'private to baker', and waiter is asking");
        assertThat(only(no(kitchen.ask(BAKE)).others()).reason()).isEqualTo(Reason.NOT_FOR_THIS_CALLER);
    }

    @Test
    void whatIsPlannedIsSaidToBe() {
        assertThat(only(no(kitchen.knows(NEW, "lifecycle: { planned: next spring }").ask(BAKE)).others()).why())
                .isEqualTo("isn't built yet: next spring");
    }

    @Test
    void aNoNamesEveryPartOfTheRequestThatAVersionFailedOn() {
        NoMatch no = no(usual().ask(BAKE + "@2.*?oven=wood&size=large"));

        RuledOut gas = no.others().getFirst();
        assertThat(gas.reason()).isEqualTo(Reason.ASKED_FOR_SOMETHING_ELSE);
        assertThat(gas.failed()).containsExactly("@2.*", "oven=wood", "size=large");
        assertThat(gas.why()).isEqualTo("isn't one of 2.*, and has oven=gas, not wood, and doesn't say what its size is");
        assertThat(no.others().get(1).why()).startsWith("is the one serving now, but isn't one of 2.*");
    }

    @Test
    void aNameNobodyKnowsIsANoToo() {
        assertThat(no(usual().ask("pkg:kitchen/fry")).why()).isEqualTo("the catalogue has nothing called pkg:kitchen/fry");
        assertThat(no(kitchen.ask("pkg:garden/bake")).others()).isEmpty();
    }

    @Test
    void everyAnswerIsKeptWithWhoAskedAndWhereTheyWereSent() {
        usual().ask(BAKE + "?oven=gas", "baker");
        kitchen.ask(BAKE + "?oven=wood", "baker");
        kitchen.closed = true;
        assertThat(kitchen.ask(BAKE)).isEqualTo(new CannotTell(new Request(Address.parse(BAKE), null),
                "the inventory can't say what is running: nobody is in", List.of()));

        assertThat(kitchen.concierge().asked()).extracting(Asked::caller, Asked::wanted, Asked::version, Asked::where)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("baker", BAKE + "?oven=gas", GAS, CELLAR),
                        org.assertj.core.groups.Tuple.tuple("baker", BAKE + "?oven=wood", null, null),
                        org.assertj.core.groups.Tuple.tuple(null, BAKE, null, null));
    }

    @Test
    void anAnswerThatCantBeRecordedIsStillGiven() throws Exception {
        Files.createDirectory(dir.resolve("asked.jsonl"));
        Directions d = directions(usual().ask(BAKE));
        assertThat(d.version()).hasToString(ELECTRIC);
        assertThat(d.warnings()).singleElement().asString().startsWith("this answer couldn't be recorded: cannot write");
    }

    static final String TWO_WAYS = "access: { via: envelope }\n    other-ways: { ways: [ { via: adapter, adapter:"
            + " { method: GET, path: /bake, reply: { loaf: loaf }, schema: pkg:schema/loaf@1.0 } } ] }";

    @Test
    void theDirectionsGiveEveryWayToCallIt() {
        Directions d = directions(kitchen.knows(ELECTRIC, TWO_WAYS).runs(ELECTRIC, WALL).table("serve", ELECTRIC, WALL)
                .ask(BAKE));

        assertThat(d.ways()).extracting(dev.amorphic.catalogue.Catalogue.Access::speaks).containsExactly("envelope", "rest");
        assertThat(d.access()).isEqualTo(d.ways().getFirst());
    }

    @Test
    void nobodyOutsideCanCallOneInsideTheProgram() {
        Directions d = directions(kitchen.knows(ELECTRIC, TWO_WAYS).table("serve", ELECTRIC, null).ask(BAKE));

        assertThat(d.where()).isNull();
        assertThat(d.ways()).isEmpty();
    }

    @Test
    void theWaysAreStillThereWhenTheAnswerCantBeRecorded() throws Exception {
        Files.createDirectory(dir.resolve("asked.jsonl"));
        Directions d = directions(kitchen.knows(ELECTRIC, TWO_WAYS).runs(ELECTRIC, WALL).table("serve", ELECTRIC, WALL)
                .ask(BAKE));

        assertThat(d.warnings()).isNotEmpty();
        assertThat(d.ways()).hasSize(2);
    }

    static final String BY_ENVELOPE = "access: { via: envelope }";
    static final String BY_REST = "access: { via: adapter, adapter: { method: GET, path: /bake, reply: { loaf: loaf },"
            + " schema: pkg:schema/loaf@1.0 } }";

    @Test
    void whoeverSaysHowTheyWillAskIsToldThatWay() {
        kitchen.knows(ELECTRIC, TWO_WAYS).runs(ELECTRIC, WALL).table("serve", ELECTRIC, WALL);

        assertThat(directions(kitchen.askedWith("rest", BAKE)).access().speaks()).isEqualTo("rest");
        assertThat(directions(kitchen.askedWith("envelope", BAKE)).access().speaks()).isEqualTo("envelope");
        assertThat(directions(kitchen.askedWith("rest", BAKE)).ways()).hasSize(2);
    }

    @Test
    void oneThatCanBeAskedThatWayIsBetterThanTheOneServingNow() {
        kitchen.knows(GAS, BY_REST).knows(ELECTRIC, BY_ENVELOPE).runs(GAS, CELLAR).runs(ELECTRIC, WALL)
                .table("serve", ELECTRIC, WALL).hasServed(GAS, CELLAR);
        Directions d = directions(kitchen.askedWith("rest", BAKE));

        assertThat(d.version()).hasToString(GAS);
        RuledOut electric = only(d.others());
        assertThat(electric.reason()).isEqualTo(Reason.ASKED_ANOTHER_WAY);
        assertThat(electric.failed()).containsExactly("rest");
        assertThat(electric.why()).isEqualTo("is the one serving now, but can only be asked with an envelope");
    }

    @Test
    void aNoSaysWhatCouldStandInFrontOfTheOneThatDoesTheWork() {
        kitchen.knows(GAS, BY_ENVELOPE).knows(ELECTRIC, BY_ENVELOPE).runs(GAS, CELLAR).runs(ELECTRIC, WALL)
                .table("serve", ELECTRIC, WALL).hasServed(GAS, CELLAR);

        NoMatch no = no(kitchen.askedWith("rest", BAKE));
        assertThat(no.why()).isEqualTo("nothing that can be used now meets " + BAKE + ", asked over REST");
        assertThat(no.couldBe()).containsExactly(
                new Answer.Suggestion(Address.parse(ELECTRIC), WALL, "rest", "envelope"),
                new Answer.Suggestion(Address.parse(GAS), CELLAR, "rest", "envelope"));
        assertThat(no(kitchen.askedWith("rest", BAKE + "?oven=gas")).couldBe()).extracting(Answer.Suggestion::worker)
                .containsExactly(Address.parse(GAS));
    }

    @Test
    void oneThatAnswersOnlyOverRestCouldBeAskedWithAnEnvelopeToo() {
        NoMatch no = no(kitchen.knows(GAS, BY_REST).runs(GAS, CELLAR).table("serve", GAS, CELLAR).askedWith("envelope", BAKE));

        assertThat(only(no.others()).why()).isEqualTo("is the one serving now, but can only be asked over REST");
        assertThat(no.couldBe().getFirst().inWords()).isEqualTo(GAS + " at " + CELLAR
                + ", behind something that is asked with an envelope and passes it on over REST");
    }

    static final String MODULE = """
            contract: { request: pkg:schema/bake@1.0, ensures: { loaf: pkg:schema/loaf@1.0 is baked } }
                owner: { name: ovens }
                module: { starts: Oven, room: { memory: 64 MB, processors: 0.1 } }""";
    static final String RECIPE = """
            - entry: pkg:kitchen/hatch
              about: { kind: tooling, description: Passes things through. }
            - entry: pkg:kitchen/hatch@1.0
              placement: { locations: [local] }
            - entry: pkg:recipe/through-a-hatch@1.0
              about: { description: Puts a hatch in front of an oven., owner: joiner }
              needs:
                parts: { hatch: { is: pkg:kitchen/hatch@1.0 }, oven: { any: { oven: electric } } }
                room: { memory: 64 MB, processors: 0.1 }
              front: { part: hatch, for: oven, asked: rest }
            """;
    static final String FILLED = """
            - entry: pkg:recipe/bake-through-a-hatch@1.0
              about: { description: Baking through a hatch. }
              fills: { recipe: pkg:recipe/through-a-hatch@1.0, with: { oven: "pkg:kitchen/bake@1.1?oven=electric" } }
            """;

    /** An electric oven that fits the recipe, and a gas one that doesn't. */
    private Kitchen withARecipe() {
        return kitchen.says(MODULES).knows(GAS, BY_ENVELOPE).knows(ELECTRIC, BY_ENVELOPE + "\n    " + MODULE).runs(GAS, CELLAR)
                .runs(ELECTRIC, WALL).table("serve", ELECTRIC, WALL).hasServed(GAS, CELLAR).says(RECIPE);
    }

    static final String MODULES = """
            - entry: pkg:schema/owner@1.0
              content: { file: src/test/resources/dev/amorphic/concierge/owner.json }
            - entry: pkg:definition/version@1.2
              aspects:
                placement: { schema: pkg:schema/catalogue-placement@1.0 }
                access: { schema: pkg:schema/catalogue-access@1.0 }
                contract: { schema: pkg:schema/catalogue-contract@1.0, fixed: true }
                visibility: { schema: pkg:schema/catalogue-visibility@1.0 }
                lifecycle: { schema: pkg:schema/catalogue-lifecycle@1.0 }
                other-ways: { schema: pkg:schema/catalogue-other-ways@1.0 }
                module: { schema: pkg:schema/catalogue-module@1.0, fixed: true }
                owner: { schema: pkg:schema/owner@1.0 }
            """;

    @Test
    void aNoNamesTheRecipeThatWouldMakeAYes() {
        NoMatch no = no(withARecipe().askedWith("rest", BAKE));

        assertThat(no.couldBe()).extracting(Answer.Suggestion::inWords).containsExactly(
                ELECTRIC + ", made into something that is asked over REST by following pkg:recipe/through-a-hatch@1.0",
                GAS + " at " + CELLAR + ", behind something that is asked over REST and passes it on with an envelope");
        assertThat(no.couldBe()).extracting(Answer.Suggestion::takes).containsOnly(Accept.NEW);
        assertThat(no.further()).contains(Accept.NEW);
    }

    @Test
    void oneThatWasApprovedBeforeTakesLess() {
        NoMatch no = no(withARecipe().says(FILLED).askedWith("rest", BAKE));

        assertThat(no.couldBe().getFirst().inWords()).isEqualTo(ELECTRIC + ", as pkg:recipe/bake-through-a-hatch@1.0, which is"
                + " approved and has to be started");
        assertThat(no.further()).contains(Accept.KNOWN);
    }

    static final Address THROUGH = Address.parse("pkg:recipe/bake-through-a-hatch@1.0");
    static final String HATCH = "http://hatch";
    static final String CALLED = "  access: { via: adapter, adapter: { method: GET, path: /bake, query: { loaf: loaf } } }\n";

    /** The recipe was approved, and somebody has started what it makes. */
    private Kitchen withAHatch(String access) {
        return withARecipe().says(FILLED + access).runsAs(THROUGH.toString(), HATCH, "pkg:instance/hatch-1");
    }

    /** The hatch belongs to the waiter, who has given it up. */
    private static final Sharing THE_WAITERS = new Sharing() {
        @Override
        public java.util.Optional<String> kept(String instance, String caller) {
            return "waiter".equals(caller) ? java.util.Optional.empty() : java.util.Optional.of("is the waiter's");
        }

        @Override
        public boolean owns(String instance, String caller) {
            return false;
        }

        @Override
        public java.util.Optional<String> notice(String instance) {
            return java.util.Optional.of(instance + " won't be there for long");
        }
    };

    private Answer asks(String caller, String speaks) {
        return kitchen.concierge().ask(new Request(Address.parse(BAKE), caller, speaks), Duration.ofSeconds(3));
    }

    @Test
    void whatWasMadeForSomebodyElseIsKeptForThem() {
        withAHatch(CALLED).sharing = THE_WAITERS;

        assertThat(directions(asks("waiter", "rest")).warnings()).containsExactly("pkg:instance/hatch-1 won't be there for long");
        NoMatch no = no(asks("chef", "rest"));
        assertThat(no.others()).filteredOn(o -> o.reason() == Reason.SOMEBODY_ELSES).singleElement().matches(o -> o.version().toString()
                .equals(ELECTRIC) && o.failed().equals(java.util.List.of("pkg:instance/hatch-1"))
                && o.why().equals("runs inside pkg:instance/hatch-1, which is the waiter's"));
        assertThat(no.couldBe()).noneMatch(s -> s.worker().toString().equals(ELECTRIC));
        assertThat(kitchen.concierge().asked().getLast().where()).isNull();

        // The oven itself is nobody's, and nothing is said about it.
        assertThat(directions(asks("chef", "envelope"))).matches(d -> d.where().equals(WALL) && d.warnings().isEmpty());
    }

    @Test
    void anotherOneIsUsedIfThatIsShared() {
        withAHatch(CALLED).runsAs(THROUGH.toString(), "http://other-hatch", "pkg:instance/hatch-2").sharing = new Sharing() {
            @Override
            public java.util.Optional<String> kept(String instance, String caller) {
                return instance.endsWith("hatch-1") ? java.util.Optional.of("is the waiter's") : java.util.Optional.empty();
            }

            @Override
            public boolean owns(String instance, String caller) {
                return false;
            }

            @Override
            public java.util.Optional<String> notice(String instance) {
                return java.util.Optional.empty();
            }
        };
        assertThat(directions(asks("chef", "rest")).where()).isEqualTo("http://other-hatch");
    }

    @Test
    void aCallersOwnComesBeforeOneThatIsShared() {
        withAHatch(CALLED).runsAs(THROUGH.toString(), "http://other-hatch", "pkg:instance/hatch-2").sharing = new Sharing() {
            @Override
            public java.util.Optional<String> kept(String instance, String caller) {
                return java.util.Optional.empty();
            }

            @Override
            public boolean owns(String instance, String caller) {
                return instance.endsWith("chef".equals(caller) ? "hatch-2" : "hatch-1");
            }

            @Override
            public java.util.Optional<String> notice(String instance) {
                return java.util.Optional.empty();
            }
        };
        assertThat(directions(asks("chef", "rest")).where()).isEqualTo("http://other-hatch");
        assertThat(directions(asks("waiter", "rest")).where()).isEqualTo(HATCH);
    }

    @Test
    void whatWasMadeFromARecipeIsUsedOnceItRuns() {
        Directions to = directions(withAHatch(CALLED).askedWith("rest", BAKE));

        assertThat(to.version()).hasToString(ELECTRIC);
        assertThat(to.where()).isEqualTo(HATCH);
        assertThat(to.instance()).isEqualTo("pkg:instance/bake-1.1?host=hatch-1");
        assertThat(to.through()).isEqualTo(THROUGH);
        assertThat(to.access().adapter().path()).isEqualTo("/bake");
        assertThat(to.ways()).containsExactly(to.access());
        assertThat(to.why()).isEqualTo("it is the one serving now, inside what was made from " + THROUGH);
        assertThat(kitchen.concierge().asked().getLast().through()).isEqualTo(THROUGH.toString());

        // Others go straight to the oven, as before.
        for (String speaks : new String[] {"envelope", null}) {
            Directions straight = directions(kitchen.askedWith(speaks, BAKE));
            assertThat(straight.where()).isEqualTo(WALL);
            assertThat(straight.through()).isNull();
        }
    }

    @Test
    void whoeverWantsNothingInBetweenIsToldThatThereIsSomething() {
        withAHatch(CALLED);
        NoMatch no = no(kitchen.concierge().ask(new Request(Address.parse(BAKE), null, "rest").accepting(Accept.SINGLE),
                Duration.ofSeconds(3)));

        assertThat(no.couldBe().getFirst().inWords()).isEqualTo(ELECTRIC + ", as " + THROUGH + ", which is running at " + HATCH);
        assertThat(no.further()).contains(Accept.RUNNING);
    }

    @Test
    void nobodyIsSentToWhatWasMadeIfTheCatalogueDoesntSayHowToCallIt() {
        assertThat(no(withAHatch("").askedWith("rest", BAKE)).couldBe()).isNotEmpty();
    }

    @Test
    void nobodyIsSentToWhatWasMadeUnlessItIsThereAndTheirsToUse() {
        withARecipe().says(FILLED + CALLED + "  visibility: { stage: private, callers: [waiter] }\n")
                .runsAs(THROUGH.toString(), HATCH, "pkg:instance/hatch-1");
        assertThat(directions(kitchen.concierge().ask(new Request(Address.parse(BAKE), "waiter", "rest"), Duration.ofSeconds(3))).where())
                .isEqualTo(HATCH);
        no(kitchen.concierge().ask(new Request(Address.parse(BAKE), "guest", "rest"), Duration.ofSeconds(3)));
    }

    /** The oven that was serving has gone, and another is in its place. The one behind the hatch still bakes. */
    @Test
    void whatWasMadeIsUsedEvenIfTheTableHasMovedOnAndOnlyByThoseWhoAskInItsWay() {
        String other = "pkg:kitchen/bake@1.7?oven=wood";
        kitchen.says(MODULES).knows(ELECTRIC, BY_ENVELOPE + "\n    " + MODULE).knows(other, BY_ENVELOPE)
                .runs(other, "http://yard").table("serve", other, "http://yard")
                .says(RECIPE + FILLED + CALLED).runsAs(THROUGH.toString(), HATCH, "pkg:instance/hatch-1");

        assertThat(directions(kitchen.askedWith("rest", BAKE)).where()).isEqualTo(HATCH);
        for (String speaks : new String[] {"envelope", null}) {
            NoMatch no = no(kitchen.askedWith(speaks, BAKE + "@1.1"));
            assertThat(no.others()).anySatisfy(o -> assertThat(o.why()).isEqualTo("runs only inside what was made from " + THROUGH
                    + ", which is asked over REST"));
        }
    }

    @Test
    void whatHasAnotherVersionInsideIsntUsed() {
        String other = "pkg:kitchen/bake@1.7?oven=wood";
        Directions to = directions(withAHatch(CALLED).knows(other).runs(other, "http://yard").table("serve", other, "http://yard")
                .askedWith("rest", BAKE));
        assertThat(to.version()).hasToString(ELECTRIC);
        no(kitchen.askedWith("rest", BAKE + "@1.7"));
    }

    @Test
    void oneThatStoppedAnsweringIsntUsed() {
        no(withARecipe().says(FILLED + CALLED).stands(THROUGH.toString(), HATCH, dev.amorphic.inventory.Binding.State.LOST, "silent")
                .askedWith("rest", BAKE));
    }

    /** While one takes the place of another, both are there for a moment. */
    @Test
    void theOneFromTheNewerRecipeIsUsed() {
        String second = FILLED.replace("bake-through-a-hatch@1.0", "bake-through-a-hatch@1.1") + CALLED;
        Directions to = directions(withAHatch(CALLED).says(second)
                .runsAs("pkg:recipe/bake-through-a-hatch@1.1", "http://z-hatch", "pkg:instance/hatch-2").askedWith("rest", BAKE));

        assertThat(to.where()).isEqualTo("http://z-hatch");
    }

    @Test
    void lookingKeepsNoRecord() {
        Concierge concierge = withARecipe().concierge();
        assertThat(concierge.look(new Request(Address.parse(BAKE), null), Duration.ofSeconds(3))).isInstanceOf(Directions.class);
        assertThat(concierge.asked()).isEmpty();
    }

    @Test
    void howFarACallerWillGoIsRememberedAndChangesNoAnswerHere() {
        withARecipe().says(FILLED);
        for (Accept accept : Accept.values()) {
            NoMatch no = no(kitchen.concierge().ask(new Request(Address.parse(BAKE), null, "rest").accepting(accept),
                    Duration.ofSeconds(3)));
            assertThat(no.couldBe()).hasSize(2);
            assertThat(no.further().isPresent()).isEqualTo(!accept.reaches(Accept.KNOWN));
        }
        assertThat(kitchen.concierge().asked()).extracting(Asked::accept).containsExactly("single", null, "known", "new");
    }

    @Test
    void goingFurtherIsntSuggestedIfNobodyHasARecipe() {
        NoMatch no = no(kitchen.knows(GAS, BY_ENVELOPE).runs(GAS, CELLAR).table("serve", GAS, CELLAR).askedWith("rest", BAKE));

        assertThat(no.couldBe()).hasSize(1);
        assertThat(no.further()).isEmpty();
    }

    @Test
    void howFarIsOneOfFourWordsInOrder() {
        assertThat(new Request(Address.parse(BAKE), null).accept()).isEqualTo(Accept.RUNNING);
        for (Accept a : Accept.values()) {
            assertThat(Accept.of(a.word())).isEqualTo(a);
        }
        assertThat(Accept.values()).extracting(Accept::word).containsExactly("single", "running", "known", "new");
        assertThat(Accept.NEW.reaches(Accept.KNOWN)).isTrue();
        assertThat(Accept.KNOWN.reaches(Accept.KNOWN)).isTrue();
        assertThat(Accept.RUNNING.reaches(Accept.KNOWN)).isFalse();
        assertThatThrownBy(() -> Accept.of("NEW")).hasMessage("a caller accepts single, running, known or new, not 'NEW'");
    }

    @Test
    void oneInsideTheProgramWouldHaveToBeInsideTheFrontToo() {
        NoMatch no = no(kitchen.knows(ELECTRIC, TWO_WAYS).table("serve", ELECTRIC, null).askedWith("rest", BAKE));

        assertThat(only(no.others()).why()).isEqualTo("is the one serving now, but runs only inside the program");
        assertThat(no.couldBe()).containsExactly(new Answer.Suggestion(Address.parse(ELECTRIC), null, "rest", null));
        assertThat(no.couldBe().getFirst().inWords())
                .isEqualTo(ELECTRIC + ", behind something that is asked over REST and runs it inside");
    }

    @Test
    void theSameVersionOutsideIsUsedWhenTheOneInsideCantBeAsked() {
        kitchen.knows(ELECTRIC, TWO_WAYS).table("serve", ELECTRIC, null).runs(ELECTRIC, WALL).hasServed(ELECTRIC, WALL);

        assertThat(directions(kitchen.ask(BAKE)).where()).isNull();
        assertThat(directions(kitchen.askedWith("rest", BAKE)).where()).isEqualTo(WALL);
    }

    @Test
    void nothingIsSuggestedThatAFrontCouldntPutRight() {
        // One the caller may not have, one on trial, one that isn't running, and one that is the wrong kind.
        kitchen.knows(GAS, BY_ENVELOPE + "\n    visibility: { stage: private, callers: [baker] }").runs(GAS, CELLAR)
                .table("serve", GAS, CELLAR).knows(ELECTRIC, BY_ENVELOPE).runs(ELECTRIC, WALL).table("canary", ELECTRIC, WALL)
                .knows(NEW, BY_ENVELOPE);
        assertThat(no(kitchen.askedWith("rest", BAKE)).couldBe()).isEmpty();

        openTheKitchen();
        kitchen.knows(GAS, BY_ENVELOPE).runs(GAS, CELLAR).table("serve", GAS, CELLAR);
        assertThat(no(kitchen.askedWith("rest", BAKE + "?oven=wood")).couldBe()).isEmpty();
    }

    @Test
    void nothingNewIsSuggestedOnOneThatWasWithdrawnOrThatNobodyKnowsHowToCall() {
        kitchen.knows(GAS, BY_ENVELOPE + "\n    lifecycle: { withdrawn: it burns the crust }").runs(GAS, CELLAR)
                .hasServed(GAS, CELLAR);
        NoMatch withdrawn = no(kitchen.askedWith("rest", GAS));
        assertThat(only(withdrawn.others()).why()).isEqualTo("would do, but can only be asked with an envelope");
        assertThat(withdrawn.couldBe()).isEmpty();

        openTheKitchen();
        NoMatch unknown = no(kitchen.knows(GAS).runs(GAS, CELLAR).table("serve", GAS, CELLAR).askedWith("rest", BAKE));
        assertThat(only(unknown.others()).why()).isEqualTo("is the one serving now, but the catalogue doesn't say how to call it");
        assertThat(unknown.couldBe()).isEmpty();
    }

    @Test
    void whoeverDoesntSayHowIsNeverToldThatTheyCant() {
        NoMatch no = no(kitchen.knows(GAS).ask(BAKE));
        assertThat(only(no.others()).reason()).isEqualTo(Reason.NOT_RUNNING);
        assertThat(no.couldBe()).isEmpty();
    }

    @Test
    void howTheyWouldAskIsKeptInTheRecord() {
        kitchen.knows(GAS, BY_ENVELOPE).runs(GAS, CELLAR).table("serve", GAS, CELLAR);
        kitchen.askedWith("rest", BAKE);
        kitchen.askedWith("envelope", BAKE);
        kitchen.ask(BAKE);

        assertThat(kitchen.concierge().asked()).extracting(Asked::speaks, Asked::where)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("rest", null),
                        org.assertj.core.groups.Tuple.tuple("envelope", CELLAR),
                        org.assertj.core.groups.Tuple.tuple(null, CELLAR));
    }

    @Test
    void whatCouldBeIsStillThereWhenTheAnswerCantBeRecorded() throws Exception {
        Files.createDirectory(dir.resolve("asked.jsonl"));
        NoMatch no = no(kitchen.knows(GAS, BY_ENVELOPE).runs(GAS, CELLAR).table("serve", GAS, CELLAR).askedWith("rest", BAKE));

        assertThat(no.warnings()).isNotEmpty();
        assertThat(no.couldBe()).hasSize(1);
    }

    @Test
    void aWayNobodyHasHeardOfIsRefused() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> kitchen.askedWith("pigeon", BAKE))
                .hasMessage("a caller asks with rest or envelope, not 'pigeon'");
    }

    @Test
    void oneVersionInTwoPlacesIsOneAnswerAndTheOtherPlaceIsUsedWhenItStops() {
        kitchen.knows(GAS).table("serve", GAS, WALL).runs(GAS, WALL).runs(GAS, CORNER).hasServed(GAS, CORNER);
        assertThat(directions(kitchen.ask(BAKE)).where()).isEqualTo(WALL);
        assertThat(directions(kitchen.ask(BAKE)).others()).isEmpty();

        openTheKitchen();
        kitchen.knows(GAS).table("serve", GAS, WALL).stands(GAS, WALL, Binding.State.LOST, "no answer").runs(GAS, CORNER)
                .hasServed(GAS, CORNER);
        assertThat(directions(kitchen.ask(BAKE)).where()).isEqualTo(CORNER);
    }
}
