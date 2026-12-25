package dev.amorphic.making;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.concierge.Accept;
import dev.amorphic.concierge.Answer;
import dev.amorphic.inventory.Binding;
import dev.amorphic.inventory.HttpMetaProbe;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.InventorySnapshot;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The larder over REST was approved. The head waiter starts it, others find it, and it is replaced when it is out of date. */
class RunningTest {

    private static final Duration LOOK = Duration.ofSeconds(5);
    private static final Address LARDER_1_1 = Address.parse("pkg:kitchen/larder@1.1?lang=java");
    private static final Address REPLACEMENT = Address.parse("pkg:recipe/larder-over-rest@1.1");

    @TempDir
    Path dir;
    Kitchen kitchen;

    @BeforeEach
    void open() throws IOException {
        kitchen = Kitchen.usual(dir);
    }

    @AfterEach
    void close() {
        kitchen.close();
    }

    private Running.Outcome start(Address recipe) throws IOException {
        return kitchen.running().start(recipe, "Ana", "head-waiter", kitchen.stock(), 0);
    }

    private Made started() throws IOException {
        kitchen.approved();
        return ((Running.Started) start(Kitchen.LARDER_OVER_REST)).made();
    }

    private static String why(Running.Outcome outcome) {
        return ((Running.Refused) outcome).why();
    }

    private Answer.Directions sent(String caller) {
        return ((Reply.Use) kitchen.making().ask(Kitchen.over("rest", caller, Accept.RUNNING), LOOK)).directions();
    }

    private static String get(String url) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(url)).build(),
                HttpResponse.BodyHandlers.ofString()).body();
    }

    private List<InventorySnapshot.Standing> standings() {
        return ((Inventory.Observed) kitchen.inventory.observe(LOOK)).snapshot().standings();
    }

    @Test
    void theWaitersNextQuestionIsAnsweredOverRest() throws Exception {
        Made made = started();
        assertThat(made.instance()).isEqualTo("pkg:instance/larder-over-rest-1.0-1");
        assertThat(made.owner()).isEqualTo("head-waiter");

        for (String caller : List.of("head-waiter")) {
            Answer.Directions to = sent(caller);
            assertThat(to.version()).isEqualTo(Kitchen.LARDER_1);
            assertThat(to.where()).isEqualTo(made.where());
            assertThat(to.instance()).isEqualTo("pkg:instance/larder-1.0?host=larder-over-rest-1.0-1");
            assertThat(to.through()).isEqualTo(Kitchen.LARDER_OVER_REST);
            assertThat(to.why()).isEqualTo("it is the one serving now, inside what was made from pkg:recipe/larder-over-rest@1.0");
            assertThat(to.access().adapter().query()).containsExactly(Map.entry("shelf", "shelf"));
            assertThat(get(to.where() + to.access().adapter().path() + "?shelf=top"))
                    .isEqualTo("{\"shelf\":\"top\",\"has\":[\"honey\"]}");
        }
        // Whoever doesn't say how they will ask is sent to the one inside the program, as before.
        assertThat(((Reply.Use) kitchen.making().ask(Kitchen.over(null, "chef", Accept.RUNNING), LOOK)).directions().where()).isNull();
    }

    @Test
    void whoeverWantsNothingInBetweenIsToldThatItIsThere() throws IOException {
        Made made = started();
        assertThat(((Reply.No) kitchen.asks(Accept.SINGLE)).next()).containsExactly("it could be pkg:kitchen/larder@1.0?lang=java, as"
                + " pkg:recipe/larder-over-rest@1.0, which is running at " + made.where(), "to have that, ask again and accept running");
    }

    @Test
    void itSaysWhoItIsAndWhatIsInsideIt() throws Exception {
        assertThat(get(started().where() + "/meta")).isEqualTo("{\"address\":\"pkg:instance/larder-over-rest-1.0-1\","
                + "\"realises\":\"pkg:recipe/larder-over-rest@1.0\",\"parts\":[{\"address\":"
                + "\"pkg:instance/larder-1.0?host=larder-over-rest-1.0-1\",\"realises\":\"pkg:kitchen/larder@1.0?lang=java\"}]}");
    }

    @Test
    void onlyWhatWasApprovedIsStarted() throws IOException {
        kitchen.asks(Accept.NEW);
        kitchen.making().approve(Kitchen.PROPOSED, "Ana", "head-waiter");
        assertThat(why(start(Kitchen.LARDER_OVER_REST))).isEqualTo("pkg:recipe/larder-over-rest@1.0 hasn't been approved here, and"
                + " only what was approved can be started");
        assertThat(why(start(Kitchen.OVER_REST))).contains("hasn't been approved here");

        // Writing it in the catalogue by hand isn't approving it.
        kitchen.write("""
                  - entry: pkg:recipe/larder-over-rest@2.0
                    about: { description: Written by hand. }
                    fills: { recipe: pkg:recipe/over-rest@1.0, with: { module: "pkg:kitchen/larder@1.0?lang=java" } }
                """);
        assertThat(why(start(Address.parse("pkg:recipe/larder-over-rest@2.0")))).contains("hasn't been approved here");
        assertThat(((Reply.Ready) kitchen.asks(Accept.KNOWN)).owner()).isNull();
        for (Accept accept : List.of(Accept.KNOWN, Accept.NEW)) {
            assertThat(Listing.of(kitchen.asks(accept))).contains("which nobody approved here, so nobody may start it");
        }
        assertThat(kitchen.running().all()).isEmpty();
        assertThat(standings()).isEmpty();
    }

    @Test
    void onlyWhoeverAskedForItStartsItAndNeverTheSystem() throws IOException {
        kitchen.approved();
        Running running = kitchen.running();
        assertThat(why(running.start(Kitchen.LARDER_OVER_REST, "Kim", "larder-team", kitchen.stock(), 0))).isEqualTo("pkg:recipe/"
                + "larder-over-rest@1.0 was approved for head-waiter, who would own what is made from it, so nobody else can start it");
        assertThat(why(running.start(Kitchen.LARDER_OVER_REST, "Kim", null, kitchen.stock(), 0))).contains("nobody else can");
        assertThat(why(running.start(Kitchen.LARDER_OVER_REST, "governor", "head-waiter", kitchen.stock(), 0)))
                .isEqualTo("the system doesn't start anything: a person does");
        for (String nobody : new String[] {null, " "}) {
            assertThat(why(running.start(Kitchen.LARDER_OVER_REST, nobody, "head-waiter", kitchen.stock(), 0)))
                    .isEqualTo("say who you are, to start something");
        }
        assertThat(standings()).isEmpty();
    }

    @Test
    void whatCantBeStartedIsRefusedBeforeAnythingIs() throws IOException {
        kitchen.approved();
        Running running = kitchen.running();
        assertThat(why(running.start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", Map.of(), 0)))
                .isEqualTo("pkg:kitchen/larder@1.0?lang=java has to be given its stock (The path of the stock list.)");
        assertThat(why(kitchen.running(Map.of()).start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", kitchen.stock(), 0)))
                .isEqualTo("nobody has said where the files of pkg:kitchen/rest-layer@1.0?lang=java are, so"
                        + " pkg:recipe/larder-over-rest@1.0 can't be started here");
        try (ServerSocket taken = new ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
            assertThat(why(running.start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", kitchen.stock(), taken.getLocalPort())))
                    .startsWith("it can't be put at port " + taken.getLocalPort());
        }
        assertThat(standings()).isEmpty();
    }

    @Test
    void oneThatBreaksAsItStartsIsPutAwayAgain() throws IOException {
        kitchen.approved();
        Running running = kitchen.running();
        assertThat(why(running.start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", Map.of("stock", "nowhere.json"), 0)))
                .startsWith("it didn't start: ").contains("nowhere.json");
        assertThat(running.all()).isEmpty();
        assertThat(standings()).singleElement().matches(s -> s.state() == Binding.State.ENDED && s.why().contains("it didn't start"));

        assertThat(start(Kitchen.LARDER_OVER_REST)).isInstanceOf(Running.Started.class);
    }

    @Test
    void oneWasApprovedAndNotTwo() throws IOException {
        Made made = started();
        assertThat(why(start(Kitchen.LARDER_OVER_REST))).isEqualTo("pkg:instance/larder-over-rest-1.0-1 was made from it already, and"
                + " runs at " + made.where() + ". One was approved, and not two");
    }

    /** Two commands are two programs, so what one holds in memory is nothing to the other. */
    @Test
    void twoAtTheSameMomentStartOnlyOne() throws Exception {
        kitchen.approved();
        Map<String, String> stock = kitchen.stock();
        List<java.util.concurrent.CompletableFuture<Running.Outcome>> both = java.util.stream.Stream.of(kitchen.running(), kitchen.running())
                .map(r -> java.util.concurrent.CompletableFuture.supplyAsync(
                        () -> r.start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", stock, 0))).toList();
        List<Running.Outcome> came = both.stream().map(java.util.concurrent.CompletableFuture::join).toList();

        assertThat(came).hasAtLeastOneElementOfType(Running.Refused.class);
        assertThat(came).filteredOn(Running.Started.class::isInstance).hasSize(1);
        assertThat(kitchen.running().all()).hasSize(1);
    }

    /** Another program: it holds the lock until it is stopped. */
    static final class Holds {
        public static void main(String[] args) throws Exception {
            try (var file = java.nio.channels.FileChannel.open(Path.of(args[0]), java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.WRITE); var lock = file.lock()) {
                System.out.println("held");
                Thread.sleep(60_000);
            }
        }
    }

    @Test
    void nothingIsStartedWhileAnotherProgramIsStartingSomething() throws Exception {
        kitchen.approved();
        Process other = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp",
                System.getProperty("java.class.path"), Holds.class.getName(), dir.resolve("made.lock").toString()).start();
        try {
            assertThat(other.inputReader().readLine()).isEqualTo("held");
            assertThat(why(start(Kitchen.LARDER_OVER_REST))).startsWith("something else is being done here");
        } finally {
            other.destroyForcibly().waitFor();
        }
        assertThat(start(Kitchen.LARDER_OVER_REST)).isInstanceOf(Running.Started.class);
    }

    /** In place of the front: it says what it can see of whoever started it. */
    static final class Looks {
        public static void main(String[] args) {
            System.out.println("PATH is " + System.getenv("PATH") + ", HOME is " + System.getenv("HOME"));
        }
    }

    @Test
    void itSeesNothingOfWhoeverStartedIt() throws IOException {
        assertThat(System.getenv("PATH")).isNotNull();
        kitchen.approved();
        Running running = kitchen.running(Map.of(Kitchen.REST_LAYER, new Running.Program(Kitchen.FILES, Looks.class.getName())));
        assertThat(why(running.start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", kitchen.stock(), 0)))
                .isEqualTo("it didn't start: PATH is null, HOME is null");
    }

    /** In place of the front: it goes on running, and never answers. */
    static final class SaysNothing {
        public static void main(String[] args) throws InterruptedException {
            Thread.sleep(60_000);
        }
    }

    @Test
    void oneThatNeverAnswersIsStopped() throws IOException {
        var filled = kitchen.now().recipesOfParts().fill(Kitchen.OVER_REST, Map.of("module", Kitchen.LARDER_1));
        var host = new dev.amorphic.addressing.Instance("pkg:instance/quiet", Kitchen.OVER_REST, null);
        long before = ProcessHandle.current().children().count();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> Programs.start(new Running.Program(Kitchen.FILES,
                SaysNothing.class.getName()), Kitchen.FILES, filled, host, kitchen.stock(), "{}", Programs.free(0),
                Duration.ofSeconds(1), dir.resolve("quiet.log")))
                .isInstanceOf(IOException.class).hasMessageStartingWith("it didn't answer as pkg:instance/quiet in time");
        assertThat(ProcessHandle.current().children().count()).isEqualTo(before);
    }

    @Test
    void itIsOnlyForThoseWhoAskInItsWay() throws IOException {
        Made made = started();
        assertThat(kitchen.making().ask(Kitchen.over("envelope", "chef", Accept.RUNNING), LOOK)).isInstanceOf(Reply.No.class);

        // The menus have a newer larder now. Until this one is replaced, the waiter still has one to ask.
        kitchen.write(Kitchen.larder("1.1"));
        kitchen.serves(LARDER_1_1);
        assertThat(sent("head-waiter").where()).isEqualTo(made.where());
        assertThat(sent("head-waiter").version()).isEqualTo(Kitchen.LARDER_1);
    }

    @Test
    void whatHasStoppedIsntOutOfDate() throws Exception {
        ProcessHandle process = ProcessHandle.of(started().pid()).orElseThrow();
        kitchen.write(Kitchen.CORRECTED);
        assertThat(kitchen.running().outOfDate(LOOK)).hasSize(1);
        process.destroyForcibly();
        process.onExit().get(10, TimeUnit.SECONDS);
        assertThat(kitchen.running().outOfDate(LOOK)).isEmpty();
    }

    @Test
    void aNewerPartThatWasWithdrawnIsntMentioned() throws IOException {
        started();
        kitchen.write(Kitchen.CORRECTED_LAYER);
        kitchen.write("""
                  - entry: pkg:kitchen/rest-layer@1.1?lang=java
                    lifecycle: { withdrawn: It drops cups. }
                """);
        assertThat(kitchen.running().outOfDate(LOOK)).isEmpty();
    }

    @Test
    void aReplacementWrittenByHandStillHasToBeApproved() throws IOException {
        started();
        kitchen.write(Kitchen.CORRECTED);
        kitchen.write("""
                  - entry: pkg:recipe/larder-over-rest@1.1
                    about: { description: Written by hand. }
                    fills: { recipe: pkg:recipe/over-rest@1.1, with: { module: "pkg:kitchen/larder@1.0?lang=java" } }
                """);
        Making.Again again = kitchen.running().again(LOOK).values().iterator().next();
        assertThat(again.ready()).isNull();
        assertThat(again.proposed().proposal().subject()).isEqualTo(Address.parse("pkg:recipe/larder-over-rest@1.2"));
    }

    @Test
    void oneThatWasWithdrawnAfterItWasApprovedIsntStarted() throws IOException {
        kitchen.approved();
        kitchen.write("""
                  - entry: pkg:kitchen/rest-layer@1.0?lang=java
                    lifecycle: { withdrawn: It drops plates. }
                """);
        assertThat(why(start(Kitchen.LARDER_OVER_REST))).contains("withdrawn (It drops plates.)");
    }

    @Test
    void oneThatStoppedByItselfCanBeStartedAgain() throws Exception {
        Made made = started();
        ProcessHandle process = ProcessHandle.of(made.pid()).orElseThrow();
        process.destroyForcibly();
        process.onExit().get(10, TimeUnit.SECONDS);
        assertThat(kitchen.running().isThere(made)).isFalse();
        assertThat(kitchen.asks(Accept.KNOWN)).isInstanceOf(Reply.Ready.class);

        Made again = ((Running.Started) start(Kitchen.LARDER_OVER_REST)).made();
        assertThat(again.instance()).isEqualTo("pkg:instance/larder-over-rest-1.0-2");
        assertThat(kitchen.running().all()).containsExactly(again);
        assertThat(sent("head-waiter").where()).isEqualTo(again.where());
    }

    @Test
    void theOneWhoOwnsItStopsIt() throws IOException {
        Made made = started();
        Address instance = Address.parse(made.instance());
        Running running = kitchen.running();
        assertThat(why(running.stop(instance, "Kim", "larder-team", "no"))).isEqualTo("pkg:instance/larder-over-rest-1.0-1 belongs to"
                + " head-waiter, so nobody else can stop it");
        assertThat(why(running.stop(instance, "governor", "head-waiter", "no"))).startsWith("the system doesn't stop anything");
        assertThat(why(running.stop(instance, "Ana", "head-waiter", " "))).startsWith("say why");
        assertThat(why(running.stop(Address.parse("pkg:instance/else"), "Ana", "head-waiter", "no"))).contains("was started here");
        assertThat(running.isThere(made)).isTrue();

        assertThat(running.stop(instance, "Ana", "head-waiter", "the tablet broke")).isInstanceOf(Running.Stopped.class);
        assertThat(running.isThere(made)).isFalse();
        assertThat(running.all()).isEmpty();
        assertThat(standings()).singleElement().matches(s -> s.state() == Binding.State.ENDED && s.why().contains("the tablet broke"));
        assertThat(kitchen.asks(Accept.KNOWN)).isInstanceOf(Reply.Ready.class);
    }

    /** Anybody on the computer can read a command line, and a record lasts. */
    @Test
    void whatItWasGivenIsKeptNowhere() throws IOException {
        Made made = started();
        String stock = kitchen.stock().get("stock");

        assertThat(ProcessHandle.of(made.pid()).orElseThrow().info().commandLine().orElse("")).doesNotContain("todays-stock");
        try (var files = Files.walk(dir)) {
            for (Path f : files.filter(Files::isRegularFile).filter(f -> !f.toString().equals(stock)).toList()) {
                assertThat(f).content().doesNotContain("todays-stock");
            }
        }
    }

    @Test
    void nothingIsStartedIfTheInventoryCantBeTold() throws IOException {
        kitchen.approved();
        Running running = new Running(kitchen.making(), kitchen.catalogue, timeout -> new Inventory.Unavailable("away"),
                Map.of(Kitchen.REST_LAYER, Kitchen.PROGRAM), v -> Kitchen.FILES, dir, Kitchen.CLOCK);
        assertThat(why(running.start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", kitchen.stock(), 0)))
                .isEqualTo("the inventory can't be told about it, so nobody would be sent there: this inventory can't be told anything");
        assertThat(dir.resolve("logs")).doesNotExist();
    }

    @Test
    void aFaultInTheFrontIsCorrectedAndWhatWasMadeFromTheOldOneIsReplaced() throws Exception {
        Made old = started();
        assertThat(kitchen.running().outOfDate(LOOK)).isEmpty();
        assertThat(kitchen.running().again(LOOK)).isEmpty();
        kitchen.write(Kitchen.CORRECTED);

        assertThat(kitchen.running().outOfDate(LOOK)).singleElement().satisfies(o -> {
            assertThat(o.made()).isEqualTo(old);
            assertThat(o.newer().why()).containsExactly("it was made from pkg:recipe/over-rest@1.0, and there is a"
                    + " pkg:recipe/over-rest@1.1");
            assertThat(o.newer().waiting()).isEmpty();
        });
        assertThat(kitchen.tests).isEqualTo(1);

        // It is tested again, and the same two people have to agree.
        Making.Again again = kitchen.running().again(LOOK).values().iterator().next();
        assertThat(again.proposed().proposal().subject()).isEqualTo(REPLACEMENT);
        assertThat(again.proposed().proposal().why()).isEqualTo("it would take the place of pkg:recipe/larder-over-rest@1.0: it was"
                + " made from pkg:recipe/over-rest@1.0, and there is a pkg:recipe/over-rest@1.1");
        assertThat(again.proposed().standing().left()).containsExactly("head-waiter", "larder-team");
        assertThat(kitchen.tests).isEqualTo(2);
        assertThat(why(start(REPLACEMENT))).contains("hasn't been approved here");
        assertThat(sent("head-waiter").where()).isEqualTo(old.where());

        kitchen.agreed("larder-over-rest-1.1");
        assertThat(kitchen.running().again(LOOK).values()).containsExactly(new Making.Again(null, REPLACEMENT, null));
        assertThat(kitchen.running().isThere(old)).isTrue();

        Running.Started started = (Running.Started) start(REPLACEMENT);
        assertThat(started.instead().instance()).isEqualTo(old.instance());
        assertThat(started.instead().why()).isEqualTo("pkg:instance/larder-over-rest-1.1-1 takes its place");
        assertThat(kitchen.running().isThere(old)).isFalse();
        assertThat(kitchen.running().all()).containsExactly(started.made());
        assertThat(sent("head-waiter").where()).isEqualTo(started.made().where());
        assertThat(sent("head-waiter").through()).isEqualTo(REPLACEMENT);
        assertThat(kitchen.running().outOfDate(LOOK)).isEmpty();
        assertThat(kitchen.tests).isEqualTo(2);
    }

    @Test
    void theOldOneGoesOnIfTheNewOneDoesntStart() throws IOException {
        Made old = started();
        kitchen.write(Kitchen.CORRECTED);
        kitchen.running().again(LOOK);
        kitchen.agreed("larder-over-rest-1.1");

        assertThat(kitchen.running().start(REPLACEMENT, "Ana", "head-waiter", Map.of("stock", "nowhere.json"), 0))
                .isInstanceOf(Running.Refused.class);
        assertThat(sent("head-waiter").where()).isEqualTo(old.where());
    }

    @Test
    void ifTheNewOneFailsItsTestTheOldOneStays() throws IOException {
        Made old = started();
        kitchen.write(Kitchen.CORRECTED);
        kitchen.layer = larder -> request -> {
            throw new IllegalStateException("dropped");
        };

        assertThat(kitchen.running().again(LOOK).values()).singleElement().satisfies(a -> {
            assertThat(a.proposed()).isNull();
            assertThat(a.why()).startsWith("pkg:recipe/over-rest@1.1 with pkg:kitchen/larder@1.0?lang=java was tried, and isn't proposed");
        });
        assertThat(sent("head-waiter").where()).isEqualTo(old.where());
    }

    @Test
    void aNewFrontWaitsForARecipeThatUsesIt() throws IOException {
        started();
        kitchen.write(Kitchen.CORRECTED_LAYER);

        assertThat(kitchen.running().outOfDate(LOOK)).singleElement().satisfies(o -> {
            assertThat(o.newer().why()).isEmpty();
            assertThat(o.newer().waiting()).containsExactly("there is a pkg:kitchen/rest-layer@1.1?lang=java, and no recipe uses it yet:"
                    + " that is for platform-team");
        });
        assertThat(kitchen.running().again(LOOK)).isEmpty();
    }

    @Test
    void aNewLarderCountsOnceItIsInUse() throws IOException {
        started();
        kitchen.write(Kitchen.larder("1.1"));
        kitchen.tries(LARDER_1_1);
        assertThat(kitchen.running().outOfDate(LOOK)).singleElement().satisfies(o -> {
            assertThat(o.newer().why()).isEmpty();
            assertThat(o.newer().waiting()).containsExactly("there is a pkg:kitchen/larder@1.1?lang=java, but it is on trial, as the"
                    + " shadow");
        });
        assertThat(kitchen.running().again(LOOK)).isEmpty();
        long lines;
        try (var asked = Files.lines(dir.resolve("asked.jsonl"))) {
            lines = asked.count();
        }

        kitchen.serves(LARDER_1_1);
        Making.Again again = kitchen.running().again(LOOK).values().iterator().next();
        assertThat(again.proposed().proposal().why()).isEqualTo("it would take the place of pkg:recipe/larder-over-rest@1.0: it has"
                + " pkg:kitchen/larder@1.0?lang=java inside, and there is a pkg:kitchen/larder@1.1?lang=java");
        // The system was asking for itself, and sent nobody anywhere.
        assertThat(dir.resolve("asked.jsonl")).content().hasLineCount((int) lines);

        kitchen.agreed("larder-over-rest-1.1");
        assertThat(((Running.Started) start(REPLACEMENT)).instead()).isNotNull();
        assertThat(sent("head-waiter").version()).isEqualTo(LARDER_1_1);
    }

    @Test
    void nobodyIsSentToOneWhoseRecipeWasWithdrawn() throws IOException {
        started();
        kitchen.write("""
                  - entry: pkg:recipe/over-rest@1.0
                    lifecycle: { withdrawn: It drops plates. }
                """);

        assertThat(kitchen.asks(Accept.RUNNING)).isInstanceOf(Reply.No.class);
        assertThat(kitchen.running().outOfDate(LOOK)).singleElement().satisfies(o -> {
            assertThat(o.newer().why()).containsExactly("pkg:recipe/over-rest@1.0 is withdrawn (It drops plates.)");
            assertThat(o.newer().waiting()).containsExactly("nothing can take its place yet");
        });
        assertThat(kitchen.running().again(LOOK)).isEmpty();

        kitchen.write(Kitchen.CORRECTED);
        assertThat(kitchen.running().again(LOOK).values()).singleElement().matches(a -> a.proposed() != null);
    }

    @Test
    void oneThatIsReachedAsSomethingElseIsntIt() throws IOException {
        Made made = started();
        assertThat(new HttpMetaProbe().ask(made.where(), LOOK).realises()).isEqualTo("pkg:recipe/larder-over-rest@1.0");
        Made another = new Made(made.schema(), made.at(), made.happened(), made.instance(), made.recipe(), made.owner(), made.by(),
                made.where(), made.pid(), made.began().minusSeconds(60), null);
        assertThat(kitchen.running().isThere(another)).isFalse();
    }
}
