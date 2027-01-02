package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * A recipe of parts can leave one open, and what fills it is checked before anything is made (spec 05, section 51). The
 * larder knows what is on the shelves. It runs inside other programs, and somebody wants to ask it over REST.
 */
class CatalogueRecipeOfPartsTest {

    static final Address OVER_REST = Address.parse("pkg:recipe/over-rest@1.0");
    static final Address LARDER_OVER_REST = Address.parse("pkg:recipe/larder-over-rest@1.0");
    static final Address LARDER = Address.parse("pkg:kitchen/larder@1.0?lang=java");
    static final Address REST_LAYER = Address.parse("pkg:kitchen/rest-layer@1.0?lang=java");

    static final String MODULES = """
            changes:
              - entry: pkg:schema/owner@1.0
                content: { file: owner.json }
              - entry: pkg:definition/version@1.1
                aspects:
                  placement: { schema: pkg:schema/catalogue-placement@1.0 }
                  access: { schema: pkg:schema/catalogue-access@1.0 }
                  contract: { schema: pkg:schema/catalogue-contract@1.0, fixed: true }
                  visibility: { schema: pkg:schema/catalogue-visibility@1.0 }
                  lifecycle: { schema: pkg:schema/catalogue-lifecycle@1.0 }
                  module: { schema: pkg:schema/catalogue-module@1.0, fixed: true }
                  owner: { schema: pkg:schema/owner@1.0 }
            """;
    static final String IS_A_MODULE = """
                module:
                  starts: kitchen.Larder
                  settings: { stock: The path of the stock list. }
                  room: { memory: 64 MB, processors: 0.1 }
            """;
    static final String OWNED = "    owner: { name: larder-team }\n";
    static final String ANSWERS = "    contract: { request: pkg:schema/larder-request@1.0,"
            + " ensures: { shelves: pkg:schema/shelves@1.0 is held } }\n";
    static final String KITCHEN = MODULES + """
              - entry: pkg:kitchen/larder
                about: { kind: capability, description: Knows what is on the shelves. }
              - entry: pkg:kitchen/larder@1.0?lang=java
                placement: { locations: [local] }
            """ + IS_A_MODULE + OWNED + ANSWERS + """
              - entry: pkg:kitchen/rest-layer
                about: { kind: tooling, description: Answers over REST for a module. }
              - entry: pkg:kitchen/rest-layer@1.0?lang=java
                placement: { locations: [local] }
            """;
    static final String RECIPE = """
              - entry: pkg:recipe/over-rest@1.0
                about: { description: Puts a REST layer in front of a Java module., owner: platform-team }
                needs:
                  parts:
                    rest-layer: { is: "pkg:kitchen/rest-layer@1.0?lang=java" }
                    module: { any: { lang: java } }
                  room: { memory: 64 MB, processors: 0.25 }
                template: { name: pkg:template/container-service }
            """;
    static final String FILLED = """
              - entry: pkg:recipe/larder-over-rest@1.0
                about: { description: "The larder, asked over REST." }
                fills: { recipe: pkg:recipe/over-rest@1.0, with: { module: "pkg:kitchen/larder@1.0?lang=java" } }
            """;

    private static CatalogueCopy read(String log) {
        return CatalogueLog.parse(log, file -> "{ \"type\": \"object\", \"required\": [\"name\"] }", "the kitchen's").fold(Address.parse("pkg:catalogue/kitchen"));
    }

    private static RecipesOfParts recipes(String log) {
        return read(log).recipesOfParts();
    }

    private static void refused(String log, String... why) {
        assertThatThrownBy(() -> read(log)).isInstanceOf(IllegalArgumentException.class).hasMessageContainingAll(why);
    }

    /** A second larder, whose entry has only what {@code aspects} says. */
    private static String another(String address, String aspects) {
        return "  - entry: " + address + "\n    placement: { locations: [local] }\n" + aspects;
    }

    private static String withdrawn(String address) {
        return "  - entry: " + address + "\n    lifecycle: { withdrawn: It lost the jam. }\n";
    }

    private static void doesntFit(String version, String aspects, String why) {
        RecipesOfParts recipes = recipes(KITCHEN + RECIPE + (aspects == null ? "" : another(version, aspects)));
        assertThatThrownBy(() -> recipes.fill(OVER_REST, Map.of("module", Address.parse(version)))).hasMessage(why);
    }

    @Test
    void aRecipeSaysWhatItNeedsAndWhichPartIsLeftOpen() {
        RecipeOfParts recipe = recipes(KITCHEN + RECIPE).recipe(OVER_REST);

        assertThat(recipe.owner()).isEqualTo("platform-team");
        assertThat(recipe.description()).isEqualTo("Puts a REST layer in front of a Java module.");
        assertThat(recipe.parts()).containsOnlyKeys("rest-layer", "module");
        assertThat(recipe.parts().get("rest-layer").is()).isEqualTo(REST_LAYER);
        assertThat(recipe.open()).containsExactly("module");
        assertThat(recipe.template()).isEqualTo(Address.parse("pkg:template/container-service"));
        assertThat(recipes(KITCHEN + RECIPE + FILLED).all()).containsExactly(recipe);
    }

    @Test
    void theLarderFillsTheGapAndTheRoomIsAddedUp() {
        FilledRecipe filled = recipes(KITCHEN + RECIPE).fill(OVER_REST, Map.of("module", LARDER));

        assertThat(filled.parts()).containsExactly(Map.entry("rest-layer", REST_LAYER), Map.entry("module", LARDER));
        assertThat(filled.room().memory()).isEqualTo(128_000_000);
        assertThat(filled.room().inWords()).isEqualTo("128 MB of memory and 0.35 of a processor");
        FilledRecipe.Module larder = filled.filled().get("module");
        assertThat(larder.owner()).isEqualTo("larder-team");
        assertThat(larder.answers()).isEqualTo(Address.parse("pkg:schema/larder-request@1.0"));
        assertThat(larder.starts()).isEqualTo("kitchen.Larder");
        assertThat(larder.settings()).containsExactly(Map.entry("stock", "The path of the stock list."));
        assertThat(filled.recipe().owner()).isEqualTo("platform-team");
    }

    @Test
    void aModuleMayLeaveWhatItAnswersToItsSpecification() {
        String later = "pkg:kitchen/larder@1.1?lang=java";
        String spec = "  - entry: pkg:kitchen/larder@1.1\n    spec: { description: Says what is on the shelves. }\n" + ANSWERS;
        FilledRecipe filled = recipes(KITCHEN + RECIPE + spec + another(later, IS_A_MODULE + OWNED))
                .fill(OVER_REST, Map.of("module", Address.parse(later)));

        assertThat(filled.filled().get("module").answers()).isEqualTo(Address.parse("pkg:schema/larder-request@1.0"));
    }

    @Test
    void aFilledRecipeHasANameOfItsOwn() {
        RecipesOfParts recipes = recipes(KITCHEN + RECIPE + FILLED);

        assertThat(recipes.filled(LARDER_OVER_REST)).isEqualTo(recipes.fill(OVER_REST, Map.of("module", LARDER)));
        assertThatThrownBy(() -> recipes.recipe(LARDER_OVER_REST)).hasMessage(
                LARDER_OVER_REST + " doesn't say what it needs: it fills " + OVER_REST);
    }

    @Test
    void whatDoesntFitIsRefusedWithTheReason() {
        String all = IS_A_MODULE + OWNED + ANSWERS;
        doesntFit("pkg:kitchen/larder@1.0?lang=python", all, "pkg:kitchen/larder@1.0?lang=python has lang=python and not"
                + " lang=java, so it can't be the module of pkg:recipe/over-rest@1.0");
        doesntFit("pkg:kitchen/larder@1.1", all, "pkg:kitchen/larder@1.1 doesn't say its lang, which has to be java, so it can't be"
                + " the module of pkg:recipe/over-rest@1.0");
        doesntFit("pkg:kitchen/larder@1.1?lang=java", OWNED + ANSWERS, "pkg:kitchen/larder@1.1?lang=java isn't a module: nothing"
                + " says how to use it in another program, so it can't be the module of pkg:recipe/over-rest@1.0");
        doesntFit("pkg:kitchen/larder@1.1?lang=java", IS_A_MODULE + ANSWERS, "pkg:kitchen/larder@1.1?lang=java has no owner, and"
                + " somebody has to agree to a new way of reaching it, so it can't be the module of pkg:recipe/over-rest@1.0");
        doesntFit("pkg:kitchen/larder@1.1?lang=java", IS_A_MODULE + OWNED, "pkg:kitchen/larder@1.1?lang=java doesn't say what it"
                + " answers, so it can't be the module of pkg:recipe/over-rest@1.0");
        doesntFit("pkg:kitchen/larder@1.1?lang=java", all + "    lifecycle: { withdrawn: It lost the jam. }\n",
                "pkg:kitchen/larder@1.1?lang=java is withdrawn (It lost the jam.), so it can't be the module of"
                        + " pkg:recipe/over-rest@1.0");
        doesntFit("pkg:kitchen/larder@1.1?lang=java", all + "    lifecycle: { planned: in March }\n",
                "pkg:kitchen/larder@1.1?lang=java isn't built yet (in March), so it can't be the module of"
                        + " pkg:recipe/over-rest@1.0");
        doesntFit("pkg:kitchen/larder@9.0?lang=java", null, "there is no pkg:kitchen/larder@9.0?lang=java here, so it can't be"
                + " the module of pkg:recipe/over-rest@1.0");
        doesntFit("pkg:kitchen/larder", null, "pkg:kitchen/larder is a capability and not a version of something, so it can't be"
                + " the module of pkg:recipe/over-rest@1.0");
    }

    @Test
    void everythingWrongIsSaidAtOnce() {
        RecipesOfParts recipes = recipes(KITCHEN + RECIPE + another("pkg:kitchen/larder@1.0?lang=python", ANSWERS));

        assertThatThrownBy(() -> recipes.fill(OVER_REST, Map.of("module", Address.parse("pkg:kitchen/larder@1.0?lang=python"),
                "garnish", LARDER))).hasMessageContainingAll("has lang=python", "isn't a module", "has no owner",
                        "leaves no part open called garnish");
        assertThatThrownBy(() -> recipes.fill(OVER_REST, Map.of())).hasMessage("pkg:recipe/over-rest@1.0 leaves its module open,"
                + " and nothing was chosen (it can be any module with lang=java)");
        assertThatThrownBy(() -> recipes.fill(OVER_REST, Map.of("module", LARDER, "rest-layer", REST_LAYER)))
                .hasMessage("pkg:recipe/over-rest@1.0 leaves no part open called rest-layer");
    }

    @Test
    void theSettingsAreCheckedBeforeAnythingIsMadeAndNoValueIsRepeated() {
        FilledRecipe filled = recipes(KITCHEN + RECIPE + FILLED).filled(LARDER_OVER_REST);

        assertThatCode(() -> filled.check(Map.of("module", Map.of("stock", "/data/stock.yaml")))).doesNotThrowAnyException();
        assertThatThrownBy(() -> filled.check(Map.of()))
                .hasMessage(LARDER + " has to be given its stock (The path of the stock list.)");
        assertThatThrownBy(() -> filled.check(Map.of("module", Map.of("stock", " ")))).hasMessageContaining("its stock");
        assertThatThrownBy(() -> filled.check(Map.of("module", Map.of("stock", "s", "password", "jam"), "garnish", Map.of())))
                .hasMessage(LARDER + " has no setting called password; pkg:recipe/over-rest@1.0 leaves no part open called garnish");
    }

    @Test
    void aFilledRecipeThatDoesntFitIsntAdded() {
        refused(KITCHEN + RECIPE + FILLED.replace("larder@1.0?lang=java", "rest-layer@1.0?lang=java"),
                "(pkg:recipe/larder-over-rest@1.0): ", "isn't a module");
        refused(KITCHEN + FILLED, "there is no pkg:recipe/over-rest@1.0 here");
        refused(KITCHEN + RECIPE + FILLED + FILLED.replace("larder-over-rest", "twice").replace("recipe/over-rest",
                "recipe/larder-over-rest"), "pkg:recipe/larder-over-rest@1.0 doesn't say what it needs");
        refused(KITCHEN + RECIPE + withdrawn("pkg:recipe/over-rest@1.0") + FILLED,
                "pkg:recipe/over-rest@1.0 is withdrawn (It lost the jam.)");
        refused(KITCHEN + withdrawn(REST_LAYER.toString()) + RECIPE, REST_LAYER + " is withdrawn");
        refused(KITCHEN + RECIPE.replace("rest-layer@1.0", "rest-layer@2.0"), "there is no pkg:kitchen/rest-layer@2.0?lang=java");
    }

    /** What was made last year is still on record, and nobody can follow it now. */
    @Test
    void aPartWithdrawnLaterLeavesTheRecipeOnRecordAndNotUsable() {
        RecipesOfParts larder = recipes(KITCHEN + RECIPE + FILLED + withdrawn(LARDER.toString()));
        assertThatThrownBy(() -> larder.filled(LARDER_OVER_REST)).hasMessageStartingWith(LARDER + " is withdrawn");
        RecipesOfParts front = recipes(KITCHEN + RECIPE + FILLED + withdrawn(REST_LAYER.toString()));
        assertThatThrownBy(() -> front.filled(LARDER_OVER_REST)).hasMessage(REST_LAYER + " is withdrawn (It lost the jam.)");
        assertThat(front.recipe(OVER_REST).open()).containsExactly("module");

        // Both are out of use, and both reasons are given. The entries can still be added to.
        RecipesOfParts both = recipes(KITCHEN + RECIPE + FILLED + withdrawn(LARDER.toString()) + withdrawn("pkg:recipe/over-rest@1.0")
                + withdrawn("pkg:recipe/larder-over-rest@1.0"));
        assertThatThrownBy(() -> both.filled(LARDER_OVER_REST)).hasMessageContainingAll(LARDER_OVER_REST + " is withdrawn",
                OVER_REST + " is withdrawn", LARDER + " is withdrawn");
    }

    private static String larder(String version, String lifecycle) {
        return "  - entry: pkg:kitchen/larder@" + version + "\n    spec: { description: Says what is on the shelves. }\n"
                + lifecycle;
    }

    @Test
    void nothingNewIsMadeFromWhatIsDeprecatedAndWhatIsThereCarriesOn() {
        String old = larder("1.1", "") + larder("1.0", "") + "  - entry: pkg:kitchen/larder@1.0\n"
                + "    lifecycle: { deprecated: { why: It can't count jars., use: pkg:kitchen/larder@1.1 } }\n";
        refused(KITCHEN + RECIPE + old + FILLED, LARDER + " was built for pkg:kitchen/larder@1.0, which is deprecated"
                + " (It can't count jars.): use pkg:kitchen/larder@1.1");
        assertThat(recipes(KITCHEN + RECIPE + FILLED + old).filled(LARDER_OVER_REST).parts()).containsValue(LARDER);

        RecipesOfParts gone = recipes(KITCHEN + RECIPE + FILLED + larder("1.0", "    lifecycle: { withdrawn: It lost the jam. }\n"));
        assertThatThrownBy(() -> gone.filled(LARDER_OVER_REST)).hasMessageContaining(
                "was built for pkg:kitchen/larder@1.0, which is withdrawn (It lost the jam.)");
    }

    @Test
    void aRecipeSaysWhatItNeedsOrFillsFromTheStartAndNotBoth() {
        String about = "  - entry: pkg:recipe/over-rest@1.0\n    about: { description: Something., owner: somebody }\n";
        refused(KITCHEN + about, "says what it 'needs', or which one it 'fills', from the start and not both");
        refused(KITCHEN + RECIPE + FILLED + FILLED.replace("larder-over-rest", "over-rest"), "from the start and not both");
        refused(KITCHEN + RECIPE.replace(", owner: platform-team", ""), "says what it needs, so somebody has to own it");
        refused(KITCHEN + RECIPE + "  - entry: pkg:recipe/over-rest@1.0\n    about: { description: Something. }\n",
                "somebody has to own it");
        refused(KITCHEN + RECIPE + FILLED + "    template: { name: pkg:template/app-module }\n",
                "takes as long to start as pkg:recipe/over-rest@1.0 says");
        refused(KITCHEN + RECIPE.replace("container-service", "steam"), "there is no pkg:template/steam here");
    }

    @Test
    void whatARecipeNeedsNeverChanges() {
        refused(KITCHEN + RECIPE + RECIPE.replace("64 MB", "32 MB"), "changes the needs of pkg:recipe/over-rest@1.0");
        refused(KITCHEN + another("pkg:kitchen/larder@1.1?lang=java", IS_A_MODULE + OWNED + ANSWERS) + RECIPE + FILLED
                + FILLED.replace("larder@1.0", "larder@1.1"), "changes the fills of pkg:recipe/larder-over-rest@1.0");
    }

    @Test
    void theFormOfARecipeIsChecked() {
        refused(KITCHEN + RECIPE.replace("over-rest@1.0", "over-rest"), "a recipe entry is at an exact version");
        refused(KITCHEN + RECIPE.replace("64 MB", "lots"), "its needs doesn't follow");
        refused(KITCHEN + RECIPE.replace("64 MB", "0 MB"), "its needs doesn't follow");
        refused(KITCHEN + RECIPE.replace("{ any: { lang: java } }", "{}"), "its needs doesn't follow");
        refused(KITCHEN + RECIPE.replace("64 MB", "99999999999999999999 GB"), "is more memory than there is");
        refused(KITCHEN + RECIPE.replace("64 MB", "9999999999999999 GB"), "is more memory than there is");
    }

    @Test
    void aRecipeWithNothingOpenIsReadyAsItIs() {
        RecipesOfParts recipes = recipes(KITCHEN + RECIPE.replace("        module: { any: { lang: java } }\n", ""));

        assertThat(recipes.recipe(OVER_REST).open()).isEmpty();
        assertThat(recipes.filled(OVER_REST).room().inWords()).isEqualTo("64 MB of memory and 0.25 of a processor");
        assertThatThrownBy(() -> recipes.filled(LARDER_OVER_REST)).hasMessage("there is no " + LARDER_OVER_REST + " here");
        assertThatThrownBy(() -> recipes.filled(LARDER)).hasMessage(LARDER + " isn't a recipe of parts");
    }

    static final String IN_FRONT = "    front: { part: rest-layer, for: module, asked: rest }\n";
    static final String FRONT = RECIPE + IN_FRONT;

    private static List<RecipesOfParts.InFront> inFront(String log, String asked, String caller) {
        return recipes(log).inFrontOf(LARDER, asked, caller);
    }

    @Test
    void aRecipeForAFrontIsFoundByHowItWouldBeAsked() {
        assertThat(recipes(KITCHEN + FRONT).recipe(OVER_REST).front())
                .isEqualTo(new RecipeOfParts.Front("rest-layer", "module", "rest"));
        assertThat(inFront(KITCHEN + FRONT, "rest", null)).containsExactly(new RecipesOfParts.InFront(OVER_REST, null));
        assertThat(inFront(KITCHEN + FRONT + FILLED, "rest", null))
                .containsExactly(new RecipesOfParts.InFront(OVER_REST, LARDER_OVER_REST));

        assertThat(inFront(KITCHEN + FRONT, "envelope", null)).isEmpty();
        assertThat(inFront(KITCHEN + RECIPE, "rest", null)).isEmpty();
        assertThat(recipes(KITCHEN + FRONT).inFrontOf(REST_LAYER, "rest", null)).isEmpty();
        assertThat(inFront(KITCHEN + FRONT + withdrawn(OVER_REST.toString()), "rest", null)).isEmpty();
        assertThat(inFront(KITCHEN + FRONT + FILLED + withdrawn(LARDER_OVER_REST.toString()), "rest", null))
                .containsExactly(new RecipesOfParts.InFront(OVER_REST, null));
        assertThat(RecipesOfParts.none().inFrontOf(LARDER, "rest", null)).isEmpty();
    }

    @Test
    void aFilledRecipeOnlyCountsForTheVersionThatFillsIt() {
        String second = another("pkg:kitchen/larder@1.1?lang=java", IS_A_MODULE + OWNED + ANSWERS);

        assertThat(recipes(KITCHEN + second + FRONT + FILLED).inFrontOf(Address.parse("pkg:kitchen/larder@1.1?lang=java"), "rest",
                null)).containsExactly(new RecipesOfParts.InFront(OVER_REST, null));
    }

    @Test
    void aRecipeIsOnlyOfferedToThoseWhoMayHaveIt() {
        String only = "    visibility: { stage: private, callers: [waiter] }\n";

        assertThat(inFront(KITCHEN + FRONT + only, "rest", "waiter")).hasSize(1);
        assertThat(inFront(KITCHEN + FRONT + only, "rest", "guest")).isEmpty();
        assertThat(inFront(KITCHEN + FRONT + FILLED + only, "rest", "waiter").getFirst().ready()).isEqualTo(LARDER_OVER_REST);
        assertThat(inFront(KITCHEN + FRONT + FILLED + only, "rest", null).getFirst().ready()).isNull();
    }

    @Test
    void whatGoesInFrontIsNamedAndWhatIsBehindIsLeftOpen() {
        refused(KITCHEN + FRONT.replace("part: rest-layer", "part: door"), "has to say exactly which version its door is");
        refused(KITCHEN + FRONT.replace("part: rest-layer", "part: module"), "has to say exactly which version its module is");
        refused(KITCHEN + FRONT.replace("for: module", "for: rest-layer"), "has a front for its rest-layer, so it has to leave");
        refused(KITCHEN + FRONT.replace("for: module", "for: cook"), "has a front for its cook, so it has to leave");
        refused(KITCHEN + FRONT.replace("asked: rest", "asked: loudly"), "its front doesn't follow");
        refused(KITCHEN + FRONT + FILLED + IN_FRONT, "puts in front what pkg:recipe/over-rest@1.0 says");
        refused(KITCHEN + FRONT + "  - entry: pkg:recipe/over-rest@1.0\n" + IN_FRONT.replace("rest }", "envelope }"),
                "changes the front of pkg:recipe/over-rest@1.0");
    }

    static final String CALLED = "    access: { via: adapter, adapter: { method: GET, path: /larder, query: { shelf: shelf } } }\n";

    @Test
    void whatIsMadeSaysHowItIsCalled() {
        RecipesOfParts.Behind behind = recipes(KITCHEN + FRONT + FILLED + CALLED).behind(LARDER_OVER_REST, null).orElseThrow();
        assertThat(behind.work()).isEqualTo(LARDER);
        assertThat(behind.access().adapter().path()).isEqualTo("/larder");

        assertThat(recipes(KITCHEN + FRONT + FILLED).behind(LARDER_OVER_REST, null)).isEmpty();
        assertThat(recipes(KITCHEN + FRONT).behind(OVER_REST, null)).isEmpty();
        assertThat(recipes(KITCHEN + FRONT).behind(LARDER_OVER_REST, null)).isEmpty();
        assertThat(recipes(KITCHEN + FRONT).behind(LARDER, null)).isEmpty();
        for (Address gone : java.util.List.of(OVER_REST, LARDER_OVER_REST, REST_LAYER)) {
            assertThat(recipes(KITCHEN + FRONT + FILLED + CALLED + withdrawn(gone.toString())).behind(LARDER_OVER_REST, null)).isEmpty();
        }
    }

    @Test
    void whatIsMadeIsOnlyForThoseWhoMayHaveTheRecipe() {
        String only = "    visibility: { stage: private, callers: [waiter] }\n";
        for (String log : java.util.List.of(KITCHEN + FRONT + only + FILLED + CALLED, KITCHEN + FRONT + FILLED + CALLED + only)) {
            assertThat(recipes(log).behind(LARDER_OVER_REST, "waiter")).isPresent();
            assertThat(recipes(log).behind(LARDER_OVER_REST, "guest")).isEmpty();
        }
    }

    @Test
    void onlyARecipeWithNothingLeftOpenSaysHowItIsCalledAndAsItsFrontIs() {
        refused(KITCHEN + FRONT + CALLED, "says how it is called, which only a recipe that fills one with a front can");
        refused(KITCHEN + RECIPE + FILLED + CALLED, "says how it is called, which only a recipe that fills one with a front can");
        refused(KITCHEN + FRONT + FILLED + "    access: { via: envelope }\n", "says that it is called with envelope, and"
                + " pkg:recipe/over-rest@1.0 has a front for rest");
        refused(KITCHEN + FRONT + FILLED + CALLED + "  - entry: pkg:recipe/larder-over-rest@1.0\n" + CALLED.replace("/larder", "/x"),
                "changes the access of pkg:recipe/larder-over-rest@1.0");
    }

    @Test
    void theNewestRecipeIsOfferedFirst() {
        String second = FRONT.replace("over-rest@1.0", "over-rest@1.10");
        String third = FRONT.replace("over-rest@1.0", "over-rest@1.9");
        assertThat(inFront(KITCHEN + FRONT + second + third, "rest", null)).extracting(f -> f.recipe().toString())
                .containsExactly("pkg:recipe/over-rest@1.10", "pkg:recipe/over-rest@1.9", "pkg:recipe/over-rest@1.0");
    }

    @Test
    void whatIsMadeTakesAsLongToStartAsItsRecipeSays() {
        RecipesOfParts recipes = recipes(KITCHEN + FRONT + FILLED);
        assertThat(recipes.template(LARDER_OVER_REST)).isEqualTo(recipes.template(OVER_REST))
                .contains(Address.parse("pkg:template/container-service"));
        assertThat(recipes.template(LARDER)).isEmpty();
        assertThat(recipes.template(Address.parse("pkg:recipe/gone@1.0"))).isEmpty();
    }

    @Test
    void whatFillsWhatCanBeLookedUp() {
        RecipesOfParts recipes = recipes(KITCHEN + RECIPE + FILLED);

        assertThat(recipes.addresses()).containsExactly(OVER_REST, LARDER_OVER_REST);
        assertThat(recipes.filling(LARDER_OVER_REST)).contains(new RecipesOfParts.Filling(OVER_REST, Map.of("module", LARDER)));
        assertThat(recipes.filling(OVER_REST)).isEmpty();
    }

    private static long memory(String written) {
        return recipes(KITCHEN + RECIPE.replace("64 MB", written)).recipe(OVER_REST).room().memory();
    }

    @Test
    void memoryIsReadInEitherKindOfUnit() {
        RecipesOfParts recipes = recipes(KITCHEN + RECIPE.replace("64 MB, processors: 0.25", "1 GiB, processors: 0.9"));

        Room room = recipes.fill(OVER_REST, Map.of("module", LARDER)).room();
        assertThat(room.memory()).isEqualTo(1_073_741_824L + 64_000_000);
        assertThat(room.inWords()).isEqualTo("1138 MB of memory and 1 processor");
        assertThat(room.and(room).inWords()).isEqualTo("2276 MB of memory and 2 processors");
        assertThat(memory("3 MB")).isEqualTo(3_000_000L);
        assertThat(memory("3 MiB")).isEqualTo(3_145_728L);
        assertThat(memory("3 GB")).isEqualTo(3_000_000_000L);
    }

    @Test
    void theListingCarriesRecipesAndNothingElseSeesThem() {
        CatalogueCopy whole = read(KITCHEN + RECIPE + FILLED);
        CatalogueCopy listing = CatalogueJson.readListing(CatalogueJson.listing(whole.listing()).toString());

        assertThat(listing.recipesOfParts().filled(LARDER_OVER_REST)).isEqualTo(whole.recipesOfParts().filled(LARDER_OVER_REST));
        assertThat(whole.catalogue()).isEqualTo(read(KITCHEN).catalogue());
    }

    @Test
    void aRecipeInOneCatalogueCanBeFilledFromAnother() {
        CatalogueCopy workshop = read(MODULES + "  - entry: pkg:kitchen/larder\n    about: { kind: capability }\n"
                + another("pkg:kitchen/larder@2.0?lang=java", IS_A_MODULE + OWNED + ANSWERS));
        RecipesOfParts both = read(KITCHEN + RECIPE).joined(List.of(workshop)).recipesOfParts();

        Address newer = Address.parse("pkg:kitchen/larder@2.0?lang=java");
        assertThat(both.fill(OVER_REST, Map.of("module", newer)).parts()).containsEntry("module", newer);
    }
}
