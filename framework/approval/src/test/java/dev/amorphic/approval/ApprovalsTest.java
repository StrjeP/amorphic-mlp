package dev.amorphic.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import dev.amorphic.addressing.Address;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A kitchen changing its menu. A new dish goes on the menu once the chef and the pastry cook, whose stations it
 * concerns, have both approved; tasting notes are signed off by the chef alone; anyone may order more flour.
 */
class ApprovalsTest {

    private static final Address MENU = Address.parse("pkg:kitchen/menu@2.0");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-21T09:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path dir;

    private Decisions log;
    private Approvals approvals;
    private String service = "lunch";

    @BeforeEach
    void open() {
        log = new FileDecisions(dir.resolve("decisions.jsonl"));
        approvals = new Approvals(log, CLOCK, () -> service);
    }

    private static Proposal newMenu() {
        return new Proposal("menu-2.0", "publish", MENU, "Every dish was tasted and liked.",
                List.of("12 of 12 tastings liked"),
                Approvers.every(List.of(new Approvers.Owner("chef", List.of("mains")),
                        new Approvers.Owner("pastry", List.of("puddings")))),
                List.of(), null, true);
    }

    private static Proposal notes() {
        return new Proposal("notes-2.0", "sign-off", MENU, "The soup is saltier on purpose.", List.of(),
                Approvers.named("chef"), List.of(), null, false);
    }

    private static Proposal flour() {
        return new Proposal("order-flour", "order", Address.parse("pkg:kitchen/flour"), "Two days left.", List.of(),
                Approvers.anyone(), List.of(), null, false);
    }

    @Test
    void theKitchensOwnRecordIsKeptWithEachDecision() {
        var note = JsonNodeFactory.instance.objectNode().put("bags", 3);
        var made = approvals.carryingOut("order-flour", List.of(flour()), "Lee", null,
                p -> new Approvals.Done(List.of("three bags ordered"), note));
        assertThat(((Approvals.Answer.Complete) made).recorded().details()).isEqualTo(note);
        approvals.decline("notes-2.0", List.of(notes()), "Sam", "chef", "Not salty enough.", note);
        approvals.stopped(newMenu(), "The pastry cook is away.", List.of(), note);
        assertThat(log.all()).extracting(Decision::how).containsExactly(Decision.MADE, Decision.DECLINED, Decision.STOPPED);
        assertThat(log.all()).allSatisfy(d -> assertThat(d.details()).isEqualTo(note));
    }

    @Test
    void aNewMenuWaitsForEveryOwner() {
        var first = approvals.approve("menu-2.0", List.of(newMenu()), "Sam", "chef", null);
        assertThat(first).isInstanceOf(Approvals.Answer.Waiting.class);
        assertThat(((Approvals.Answer.Waiting) first).left()).containsExactly("pastry");

        var second = approvals.approve("menu-2.0", List.of(newMenu()), "Kim", "pastry", null);
        assertThat(second).isInstanceOf(Approvals.Answer.Complete.class);
        assertThat(approvals.standing(newMenu()).given()).extracting(Approvals.Given::as)
                .containsExactly("chef", "pastry");
    }

    @Test
    void onlyTheOwnersMayApproveAndEachOnlyOnce() {
        assertThat(approvals.approve("menu-2.0", List.of(newMenu()), "Lee", "waiter", null))
                .isEqualTo(new Approvals.Answer.Refused(
                        "menu-2.0 is approved by the owners it concerns, chef and pastry; waiter isn't one of them"));
        approvals.approve("menu-2.0", List.of(newMenu()), "Sam", "chef", null);
        assertThat(approvals.approve("menu-2.0", List.of(newMenu()), "Sam", "chef", null))
                .isEqualTo(new Approvals.Answer.Refused("chef has already approved menu-2.0"));
    }

    @Test
    void whatIsNoLongerProposedCantBeApproved() {
        assertThat(approvals.approve("menu-2.0", List.of(), "Sam", "chef", null))
                .isEqualTo(new Approvals.Answer.Refused("nothing is proposed as menu-2.0 now"));
        assertThat(log.all()).isEmpty();
    }

    @Test
    void aNamedApproverMustBeTheOneWhoAnswers() {
        assertThat(approvals.approve("notes-2.0", List.of(notes()), "Kim", "pastry", null))
                .isEqualTo(new Approvals.Answer.Refused("notes-2.0 is for chef to approve, not pastry"));
        assertThat(approvals.approve("notes-2.0", List.of(notes()), "Sam", "chef", null))
                .isInstanceOf(Approvals.Answer.Complete.class);
    }

    @Test
    void anyoneMayOrderFlour() {
        assertThat(approvals.standing(flour()).left()).containsExactly("anyone");
        assertThat(approvals.approve("order-flour", List.of(flour()), "Lee", null, null))
                .isInstanceOf(Approvals.Answer.Complete.class);
    }

    @Test
    void aWithdrawnApprovalNoLongerCounts() {
        approvals.approve("menu-2.0", List.of(newMenu()), "Sam", "chef", null);
        var withdrawn = approvals.withdraw("menu-2.0", List.of(newMenu()), "Sam", "chef", "The fish is off.", null);
        assertThat(((Approvals.Answer.Waiting) withdrawn).left()).containsExactly("chef", "pastry");
        assertThat(approvals.withdraw("menu-2.0", List.of(newMenu()), "Kim", "pastry", null, null))
                .isEqualTo(new Approvals.Answer.Refused("pastry hasn't approved menu-2.0, so has nothing to withdraw"));
    }

    @Test
    void aStoppedWaitMakesTheApprovalsEarlier() {
        approvals.approve("menu-2.0", List.of(newMenu()), "Sam", "chef", null);
        approvals.approve("menu-2.0", List.of(newMenu()), "Kim", "pastry", null);
        approvals.stopped(newMenu(), "Dinner service went badly.", List.of("two plates sent back"));

        var standing = approvals.standing(newMenu());
        assertThat(standing.given()).isEmpty();
        assertThat(standing.earlier()).extracting(Approvals.Given::as).containsExactly("chef", "pastry");
        assertThat(standing.left()).containsExactly("chef", "pastry");

        approvals.approve("menu-2.0", List.of(newMenu()), "Sam", "chef", null);
        assertThat(approvals.standing(newMenu()).earlier()).extracting(Approvals.Given::as).containsExactly("pastry");
    }

    @Test
    void makingAProposalThatClosesStartsItsSubjectAfresh() {
        approvals.approve("notes-2.0", List.of(notes()), "Sam", "chef", null);
        approvals.approve("menu-2.0", List.of(newMenu()), "Sam", "chef", null);
        approvals.approve("menu-2.0", List.of(newMenu()), "Kim", "pastry", null);

        approvals.made(notes(), "Sam", null, null, List.of(), null);
        assertThat(approvals.standing(newMenu()).complete()).isTrue();

        Decision made = approvals.made(newMenu(), Approvals.GOVERNOR, null, null,
                List.of("pkg:catalogue/kitchen change 4"), null);
        assertThat(made.closes()).isTrue();
        assertThat(approvals.standing(newMenu()).given()).isEmpty();
        assertThat(approvals.standing(notes()).given()).isEmpty();
    }

    @Test
    void aDeclinedProposalIsNotComplete() {
        var answer = approvals.decline("order-flour", List.of(flour()), "Lee", null, "We have rye.");
        assertThat(answer).isInstanceOf(Approvals.Answer.Declined.class);
        assertThat(approvals.standing(flour()).declined()).isTrue();
        assertThat(approvals.standing(flour()).complete()).isFalse();
    }

    @Test
    void eachDecisionSaysWhenWhoAsWhomAndOnWhichService() {
        approvals.approve("menu-2.0", List.of(newMenu()), "Sam", "chef", null);
        service = "dinner";
        approvals.approve("menu-2.0", List.of(newMenu()), "Kim", "pastry", "Puddings are ready.");

        assertThat(new FileDecisions(dir.resolve("decisions.jsonl")).all()).containsExactly(
                new Decision(Decision.SCHEMA, CLOCK.instant(), "lunch", "Sam", "chef", "approved", "menu-2.0", "publish",
                        MENU, "Every dish was tasted and liked.", List.of("12 of 12 tastings liked"), List.of(), null,
                        null),
                new Decision(Decision.SCHEMA, CLOCK.instant(), "dinner", "Kim", "pastry", "approved", "menu-2.0",
                        "publish", MENU, "Puddings are ready.", List.of("12 of 12 tastings liked"), List.of(), null,
                        null));
    }

    @Test
    void decisionsAreWrittenAsText() throws Exception {
        approvals.made(flour(), "Lee", "Ordered.", null, List.of("10 kg of flour"),
                JsonNodeFactory.instance.objectNode().put("kg", 10));

        assertThat(Files.readString(dir.resolve("decisions.jsonl"))).isEqualTo("{\"schema\":\"pkg:schema/decision@1.0\","
                + "\"at\":\"2026-12-21T09:00:00Z\",\"on\":\"lunch\",\"by\":\"Lee\",\"how\":\"made\","
                + "\"proposal\":\"order-flour\",\"kind\":\"order\",\"subject\":\"pkg:kitchen/flour\",\"why\":\"Ordered.\","
                + "\"evidence\":[],\"changes\":[\"10 kg of flour\"],\"details\":{\"kg\":10}}\n");
    }

    @Test
    void linesWrittenBeforeAreReadByTheKitchensOwnReader() throws Exception {
        Path file = dir.resolve("old.jsonl");
        Files.writeString(file, "{\"when\":\"2026-11-01T08:00:00Z\",\"cook\":\"Sam\",\"did\":\"changed the soup\"}\n");

        List<Decision> read = new FileDecisions(file, old -> new Decision(Decision.SCHEMA,
                Instant.parse(old.get("when").asText()), null, old.get("cook").asText(), null, Decision.BY_HAND, null,
                null, null, old.get("did").asText(), List.of(), List.of(), old, null)).all();

        assertThat(read).extracting(Decision::by, Decision::how, Decision::why)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Sam", "by-hand", "changed the soup"));
    }

    @Test
    void linesWrittenBeforeNeedAReader() throws Exception {
        Path file = dir.resolve("old.jsonl");
        Files.writeString(file, "{\"cook\":\"Sam\"}\n");

        assertThatThrownBy(() -> new FileDecisions(file)).hasMessageContaining("decision 1 in " + file
                + " was written before pkg:schema/decision@1.0");
    }

    @Test
    void twoKitchensSharingOneLogSeeEachOthersDecisions() {
        var other = new Approvals(new FileDecisions(dir.resolve("decisions.jsonl")), CLOCK, () -> "lunch");
        approvals.approve("menu-2.0", List.of(newMenu()), "Sam", "chef", null);

        assertThat(other.approve("menu-2.0", List.of(newMenu()), "Kim", "pastry", null))
                .isInstanceOf(Approvals.Answer.Complete.class);
    }

    @Test
    void aChangeNobodyProposedThatClosesStartsItsSubjectAfresh() {
        approvals.approve("menu-2.0", List.of(newMenu()), "Sam", "chef", null);
        Decision back = approvals.byHand("Sam", "fall-back", MENU, "The old menu again.", List.of(), List.of(), null,
                true);

        assertThat(back.how()).isEqualTo("by-hand");
        assertThat(approvals.standing(newMenu()).given()).isEmpty();
    }

    @Test
    void aDecisionCanBeRecordedOnAnotherDay() {
        Decision stopped = approvals.on("dinner").stopped(newMenu(), "Dinner went badly.", List.of("cold soup"));

        assertThat(stopped.on()).isEqualTo("dinner");
        assertThat(stopped.evidence()).containsExactly("cold soup");
        assertThat(approvals.round(newMenu())).containsExactly(stopped);
    }

    @Test
    void aLogInMemoryHoldsWhatIsAdded() {
        var held = new Approvals(Decisions.inMemory(), CLOCK, null);
        held.approve("order-flour", List.of(flour()), "Lee", null, null);

        assertThat(held.standing(flour()).complete()).isTrue();
    }

    @Test
    void oneApprovalCanCarryAProposalOutAtOnce() {
        var answer = approvals.carryOut("notes-2.0", List.of(notes()), "Sam", "chef", p -> List.of("notes pinned up"));

        assertThat(answer).isInstanceOf(Approvals.Answer.Complete.class);
        assertThat(log.all()).singleElement().satisfies(d -> {
            assertThat(d.how()).isEqualTo("made");
            assertThat(d.by()).isEqualTo("Sam");
            assertThat(d.as()).isEqualTo("chef");
            assertThat(d.changes()).containsExactly("notes pinned up");
        });
    }

    @Test
    void whatCouldNotBeCarriedOutIsNotRecordedAndCanBeApprovedAgain() {
        assertThatThrownBy(() -> approvals.carryOut("order-flour", List.of(flour()), "Lee", null, p -> {
            throw new IllegalStateException("the mill is shut");
        })).hasMessage("the mill is shut");
        assertThat(log.all()).isEmpty();

        assertThat(approvals.carryOut("order-flour", List.of(flour()), "Lee", null, p -> List.of("10 kg")))
                .isInstanceOf(Approvals.Answer.Complete.class);
    }

    @Test
    void nothingIsCarriedOutForTheWrongPersonOrOnOneApprovalOfTwo() {
        List<String> done = new java.util.ArrayList<>();
        java.util.function.Function<Proposal, List<String>> doing = p -> {
            done.add(p.id());
            return List.of();
        };
        assertThat(approvals.carryOut("notes-2.0", List.of(notes()), "Kim", "pastry", doing))
                .isEqualTo(new Approvals.Answer.Refused("notes-2.0 is for chef to approve, not pastry"));
        assertThat(approvals.carryOut("menu-2.0", List.of(newMenu()), "Sam", "chef", doing)).isEqualTo(
                new Approvals.Answer.Refused("menu-2.0 needs the approval of chef and pastry, so one approval can't carry it out"));
        assertThat(approvals.carryOut("notes-2.0", List.of(), "Sam", "chef", doing))
                .isEqualTo(new Approvals.Answer.Refused("nothing is proposed as notes-2.0 now"));
        assertThat(done).isEmpty();
        assertThat(log.all()).isEmpty();
    }
}
