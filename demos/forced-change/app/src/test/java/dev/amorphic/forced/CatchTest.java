package dev.amorphic.forced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.builds.Gate;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Panels 6 and 7: returns is caught, its rewrite is withdrawn, and the next version goes back over every service. The
 * next version here is made up, in the test's own folder, so these tests don't rest on what a model wrote.
 */
class CatchTest {

    private static final Path ENV = Path.of(System.getProperty("forced.env"));
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<String> TUESDAYS_RETURN = List.of("02/03/2027", "2027-03-04");

    @TempDir
    Path folder;

    private Path records;
    private Path recordings;
    private Services services;
    private Trials trials;
    private Patching patching;
    private Governor governor;
    private Planning planning;

    private static LocalDate march(int day) {
        return LocalDate.of(2027, 3, day);
    }

    private void start() throws IOException {
        services = Services.start(ENV, records.resolve("builds"));
        trials = new Trials(ENV, records, services);
        patching = new Patching(ENV, records, recordings, services, trials);
        var notices = new Notices(ENV.resolve("notices"), services);
        governor = new Governor(notices, services, trials, patching,
                new WaysOut(ENV, records, "long-dates", notices, services, trials));
        planning = new Planning(notices, services, trials, patching);
    }

    /** The week as far as Thursday: checkout, delivery and gift-cards serve patched, and returns is on trial. */
    @BeforeEach
    void theWeekSoFar() throws IOException {
        records = folder.resolve("records");
        recordings = Files.createDirectories(folder.resolve("recordings"));
        Files.copy(ENV.resolve("recordings/tidy-dates-rewrite-1.0.json"),
                recordings.resolve("tidy-dates-rewrite-1.0.json"));
        start();
        patching.write();
        patching.prove();
        patching.approve("Ann");
        trials.day(march(1));
        patching.apply("checkout");
        trials.day(march(2));
        patching.takeOver("checkout", "you");
        patching.apply("delivery");
        patching.apply("gift-cards");
        trials.day(march(3));
        trials.replay("delivery");
        trials.replay("gift-cards");
        patching.takeOver("delivery", "you");
        patching.takeOver("gift-cards", "you");
        patching.apply("returns");
    }

    private void recordTheNextVersion() throws IOException {
        String before = "package shop;\n\nimport java.time.LocalDate;\nimport tidy.Dates;\n\nclass Till {\n"
                + "    LocalDate day(String text) {\n        return Dates.parse(text);\n    }\n}\n";
        JSON.writeValue(recordings.resolve("tidy-dates-rewrite-1.1.json").toFile(), Map.of(
                "model", "made up", "tokens", Map.of("input", 900, "output", 1100),
                "rewrite", """
                        ---
                        type: specs.openrewrite.org/v1beta/recipe
                        name: tidy.UpgradeTidyDates
                        displayName: Upgrade tidy-dates to 1.5
                        description: A person's date has the day first.
                        recipeList:
                          - org.openrewrite.java.ChangeMethodName:
                              methodPattern: tidy.Dates parseIso(String)
                              newMethodName: readIso
                          - org.openrewrite.java.InlineMethodCalls:
                              methodPattern: tidy.Dates parse(String)
                              replacement: tidy.Dates.read(arg0, tidy.DateOrder.DAY_FIRST)
                        """,
                "examples", List.of(Map.of("before", before, "after",
                        before.replace("import tidy.Dates;\n", "")
                        .replace("Dates.parse(text)", "tidy.Dates.read(text, tidy.DateOrder.DAY_FIRST)")))));
    }

    private void toTheNextVersion() throws IOException {
        trials.day(march(4));
        patching.withdraw("returns", "you");
        recordTheNextVersion();
        patching.write();
        patching.prove();
        assertEquals("rewrite approve", line("gift-cards").next());
        assertThrows(IllegalArgumentException.class, () -> patching.again(), "the first approval doesn't cover it");
        patching.approve("Ben");
    }

    private Trials.Trial trial(String service) throws IOException {
        return trials.all().stream().filter(one -> one.service().equals(service)).findFirst().orElseThrow();
    }

    private Governor.Line line(String service) throws IOException {
        return governor.look("long-dates").lines().stream().filter(one -> one.service().equals(service)).findFirst()
                .orElseThrow();
    }

    @Test
    void returnsPassesItsCasesAndIsHeldByALiveRequestWithWhatAnotherDayCosts() throws IOException {
        assertEquals(4, trial("returns").standing().casesRight());
        assertEquals(List.of(), planning.plan("long-dates").faulty(), "nothing recorded shows it yet");
        assertEquals("comparing", line("returns").state());

        trials.day(march(4));

        assertEquals(Gate.State.HELD, trial("returns").standing().state());
        assertEquals(TUESDAYS_RETURN, trial("returns").standing().differs().get(0).request());
        Governor.Line held = line("returns");
        assertEquals("held", held.state());
        assertTrue(held.waiting().contains("one more day, on a service staff use (30 requests a day)"));
        assertTrue(held.letting().startsWith("a different answer to about "));
        assertEquals(1, governor.look("long-dates").daysLeft());
        assertThrows(IllegalArgumentException.class, () -> patching.takeOver("returns", "you"),
                "a close date doesn't lower the bar");
        assertEquals("allowed", services.service("returns").answer(TUESDAYS_RETURN), "the old build still answers");
    }

    @Test
    void theCaseJoinsTheRecordedOnesAndEveryBuildThatRewriteMadeIsInDoubt() throws IOException {
        assertThrows(IllegalArgumentException.class, () -> patching.withdraw("returns", "you"), "nothing caught yet");
        trials.day(march(4));

        Patching.Withdrawn withdrawn = patching.withdraw("returns", "you");

        assertEquals(TUESDAYS_RETURN, withdrawn.joined().get(0).request());
        assertEquals("withdrawn", withdrawn.rewrite().state());
        assertTrue(withdrawn.rewrite().reason().startsWith("returns was asked 02/03/2027, 2027-03-04"));
        assertEquals("suspect", line("gift-cards").state());
        assertEquals("suspect", line("checkout").state(), "nothing says yet that it is all right");
        assertEquals(Gate.State.FAILED_CASES, trial("returns").standing().state());
        assertThrows(IllegalArgumentException.class, () -> patching.write(), "the next version isn't recorded");

        Planning.Planned plan = planning.plan("long-dates");
        assertTrue(plan.steps().get(0).does().startsWith("the AI improves the rewrite"));
        assertTrue(plan.steps().get(0).estimated());
        assertEquals(List.of(), plan.already());
        assertEquals(List.of(new Trials.Tried("returns", 11, 7)), plan.faulty(),
                "the AI's own change to returns has the same fault");
        assertNull(plan.directly(), "so there is no plan without a rewrite");
    }

    @Test
    void theNextVersionGoesBackOverEveryServiceAndOnlySomeChange() throws IOException {
        toTheNextVersion();
        String checkout = services.service("checkout").build().hash();

        Map<String, Patching.Again> again = patching.again().stream()
                .collect(Collectors.toMap(Patching.Again::service, one -> one));

        assertEquals(4, again.size());
        assertFalse(again.get("checkout").changed());
        assertFalse(again.get("delivery").changed());
        assertTrue(again.get("returns").changed());
        assertTrue(again.get("gift-cards").changed() && again.get("gift-cards").served());
        assertEquals(checkout, services.service("checkout").build().hash());
        assertEquals("done", line("checkout").state());
        assertThrows(IllegalArgumentException.class, () -> patching.again(), "nothing left to go over");
        assertEquals(2000, patching.all().get(1).tokens());
    }

    @Test
    void returnsStartsAgainAndGetsThereInTimeOnWhatItWasSentThisWeek() throws IOException {
        toTheNextVersion();
        patching.again();
        assertTrue(trial("returns").standing().cases() > 4, "what was caught joined its cases");
        assertEquals(0, trial("returns").standing().compared(), "a new build has no evidence");

        Trials.Trial replayed = trials.replay("returns");

        assertEquals(4 * 30, replayed.standing().compared());
        assertEquals(Gate.State.EARNED, replayed.standing().state());
        assertFalse(trials.day(march(4)).compared().stream().filter(one -> one.service().equals("returns")).findFirst()
                .orElseThrow().counted(), "Thursday has been counted");
        assertThrows(IllegalArgumentException.class, () -> trials.replay("returns"), "nothing left to send");
        patching.takeOver("returns", "you");
        assertEquals("allowed", services.service("returns").answer(TUESDAYS_RETURN));
    }

    @Test
    void nothingShowedGiftCardsFaultUntilSomebodyAskedForACaseThatCould() throws IOException {
        toTheNextVersion();
        patching.again();
        Trials.Trial replayed = trials.replay("gift-cards");
        assertEquals(Gate.State.EARNED, replayed.standing().state());
        assertTrue(replayed.again());
        assertFalse(replayed.apart(), "every card it was asked about runs to the end of a month");
        assertTrue(line("gift-cards").next().startsWith("case gift-cards"));

        Trials.Added added = trials.addCase("gift-cards", List.of("01/04/2027", "2027-03-04"), "you");

        assertEquals("accepted", added.should());
        assertEquals("expired", added.serving(), "the fault, live since Wednesday");
        assertEquals("accepted", added.onTrial());
        assertTrue(trial("gift-cards").apart());
        assertEquals("take-over gift-cards", line("gift-cards").next());
        assertEquals(5, trial("gift-cards").standing().casesRight());
        patching.takeOver("gift-cards", "you");
        assertEquals("accepted", services.service("gift-cards").answer(added.request()));
        assertTrue(trials.cases().stream().allMatch(sent -> sent.wrong().isEmpty()));
    }

    @Test
    void aBuildFromAWithdrawnRewriteMayNotTakeOver() throws IOException {
        // Another run: checkout has earned its place, and its rewrite is withdrawn before anybody approves it.
        records = folder.resolve("other");
        start();
        patching.write();
        patching.prove();
        patching.approve("Ann");
        patching.apply("checkout");
        patching.apply("returns");
        trials.day(march(4));
        assertEquals(Gate.State.EARNED, trial("checkout").standing().state());
        patching.withdraw("returns", "you");

        assertThrows(IllegalArgumentException.class, () -> patching.takeOver("checkout", "you"));
        recordTheNextVersion();
        patching.write();
        patching.prove();
        patching.approve("Ann");
        patching.again();
        assertEquals(Gate.State.EARNED, trial("checkout").standing().state(), "the same build keeps its evidence");
        patching.takeOver("checkout", "you");
        assertNull(line("checkout").waiting());
    }

    @Test
    void aCaseMustBeOneTheServiceCanAnswer() throws IOException {
        assertThrows(IllegalArgumentException.class, () -> trials.addCase("gift-cards", List.of("01/04/2027"), "you"));
        assertThrows(IllegalArgumentException.class,
                () -> trials.addCase("gift-cards", List.of("soon", "2027-03-04"), "you"));
        assertThrows(IllegalArgumentException.class,
                () -> trials.addCase("gift-cards", List.of("1".repeat(50), "2027-03-04"), "you"), "that is the hole");
        assertTrue(trials.addCase("delivery", List.of("2027-03-01 2027-03-02 2027-03-03"), "you").isNew(),
                "several dates are not one long one");
    }

    @Test
    void everyUseOfARewriteGivesTheSameBuildWhenDoneAgain() throws IOException {
        toTheNextVersion();
        patching.again();
        trials.replay("returns");
        patching.takeOver("returns", "Ann");

        Patching.Audit audit = patching.audit();

        assertEquals(8, audit.uses().size(), "four services, each patched by both versions");
        assertTrue(audit.uses().stream().allMatch(Patching.Checked::same));
        assertEquals(List.of(), audit.unexplained());
        Patching.Checked returns = audit.uses().stream()
                .filter(one -> one.service().equals("returns") && one.rewrite().endsWith("@1.1")).findFirst().orElseThrow();
        assertEquals("Ann", returns.approved());
        assertEquals(new Patching.Approved("Ben", "2027-03-04"), returns.allowed(), "the next version, approved by itself");
        assertEquals("Ann", audit.uses().get(0).allowed().by(), "kept after the first was withdrawn");
        assertTrue(returns.serving());
        start();
        assertEquals(audit, patching.audit(), "after a restart too");
    }

    @Test
    void aRewriteChangedInTheLogNoLongerGivesTheBuildWrittenDown() throws IOException {
        Path log = records.resolve("rewrites.jsonl");
        String was = Files.readString(log);
        assertTrue(was.contains("newMethodName: readIso"));
        Files.writeString(log, was.replace("newMethodName: readIso", "newMethodName: read"));
        start();

        Patching.Audit audit = patching.audit();

        assertTrue(audit.uses().stream().anyMatch(one -> !one.same()));
        assertTrue(audit.unexplained().contains("checkout"));
    }

    @Test
    void patchedCodeEditedByHandIsFoundEvenWhenTheDecisionIsEditedToMatch() throws IOException {
        Path code = trials.source("checkout", "1.0").resolve("src/checkout/Checkout.java");
        Files.writeString(code, Files.readString(code).replace("plusDays(2)", "plusDays(3)"));
        assertThrows(IllegalStateException.class, this::start, "the build no longer matches the decision");

        String before = trials.hash("checkout");
        String edited = Services.start(ENV, folder.resolve("elsewhere"))
                .load("checkout", trials.source("checkout", "1.0"), "edited").build().hash();
        Path decisions = records.resolve("decisions.jsonl");
        Files.writeString(decisions, Files.readString(decisions).replace(before, edited));
        start();

        assertEquals(List.of("checkout"), patching.audit().unexplained());
    }

    @Test
    void itIsAllReadBackAfterARestart() throws IOException {
        toTheNextVersion();
        patching.again();
        trials.replay("returns");
        patching.takeOver("returns", "you");
        var lines = governor.look("long-dates");
        var all = trials.all();

        start();

        assertEquals(lines, governor.look("long-dates"));
        assertEquals(all, trials.all());
        assertEquals("withdrawn", patching.all().get(0).state());
    }

    @Test
    void whatItTookSaysWhenByWhomAndWhatTheAiCost() throws IOException {
        toTheNextVersion();
        patching.again();
        trials.replay("returns");
        patching.takeOver("returns", "Ann");
        trials.replay("gift-cards");
        patching.takeOver("gift-cards", "you");
        var ways = new WaysOut(ENV, records, "long-dates", new Notices(ENV.resolve("notices"), services), services,
                trials);

        Took.Summary took = new Took(governor, services, trials, patching, ways).look("long-dates");

        Map<String, Took.Done> done = took.services().stream()
                .collect(Collectors.toMap(Took.Done::service, one -> one));
        assertEquals(new Took.Done("checkout", "customers", "done", "2027-03-02", "you", null, "1.1", 120, List.of()),
                done.get("checkout"), "the same build as before, so it has served since Tuesday");
        assertEquals("Ann", done.get("returns").by());
        assertEquals(List.of(), done.get("returns").before(), "its faulty build never served");
        assertEquals(List.of(new Took.Before("2027-03-03", "1.0")), done.get("gift-cards").before());
        assertEquals("2027-03-04", done.get("gift-cards").on());
        assertEquals("theirs", done.get("labels").state());
        assertEquals(List.of("stock-count"), took.clear());
        assertEquals(4207 + 2000, took.tokens());
        assertEquals(5340, took.directly());
        assertEquals(List.of("checkout", "returns"), took.measured().stream().sorted().toList());
        assertEquals(List.of("returns"), took.faulty().stream().map(Trials.Tried::service).toList());
    }
}
