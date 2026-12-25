package dev.amorphic.making;

import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
import dev.amorphic.approval.Proposal;
import dev.amorphic.concierge.Answer;

/** The replies and the proposals in words, for a person to read. */
public final class Listing {

    private Listing() {}

    public static String of(Reply reply) {
        return switch (reply) {
            case Reply.Use u -> "use " + u.directions().version() + at(u.directions()) + "\n    " + u.directions().why()
                    + lines(u.directions().warnings());
            case Reply.CannotTell c -> "can't tell: " + c.answer().why();
            case Reply.No n -> "no: " + n.answer().why() + lines(n.next());
            case Reply.Ready r -> (r.answer().others().stream().anyMatch(o -> o.reason() == Answer.Reason.SOMEBODY_ELSES)
                    ? "yours isn't running, but " : "not running, but ") + (r.owner() == null ? "there is " + r.recipe()
                    + ", which nobody approved here, so nobody may start it"
                    : r.recipe() + " is approved, and " + r.owner() + " may start it") + "\n    it needs " + r.needs() + "\n    "
                    + r.starts();
            case Reply.Proposed p -> "proposed, as " + of(p.proposal(), p.standing());
        };
    }

    /** Where to ask: a whole web address, if it is asked over REST. */
    private static String at(Answer.Directions d) {
        return d.where() == null ? "" : d.access() == null || !d.access().viaAdapter() ? " at " + d.where()
                : ": " + d.access().adapter().method() + " " + d.where() + d.access().adapter().path();
    }

    /** What is proposed, what it rests on, and who has agreed or still has to. */
    public static String of(Proposal p, Approvals.Standing standing) {
        StringBuilder out = new StringBuilder(p.id()).append("\n    ").append(p.why()).append(lines(p.evidence()));
        for (Approvers.Owner o : ((Approvers.Every) p.approvers()).owners()) {
            out.append("\n    ").append(standing.left().contains(o.name()) ? "waiting for " : "agreed by ").append(o.name());
            o.concerns().forEach(c -> out.append("\n        ").append(c));
        }
        return out.toString();
    }

    /** What came of somebody agreeing, or turning it down. */
    public static String of(Approvals.Answer answer) {
        return switch (answer) {
            case Approvals.Answer.Refused r -> "refused: " + r.why();
            case Approvals.Answer.Waiting w -> "recorded, and still waiting for " + String.join(" and ", w.left());
            case Approvals.Answer.Complete c -> "recorded, and " + c.recorded().changes().getFirst()
                    + (Making.KIND.equals(c.proposal().kind()) ? " adds " + c.proposal().subject() : "");
            case Approvals.Answer.Declined d -> "turned down by " + d.recorded().approver() + ": " + d.recorded().why();
        };
    }

    public static String of(Running.Outcome outcome) {
        return switch (outcome) {
            case Running.Started s -> "started: " + of(s.made()) + (s.instead() == null ? ""
                    : "\nstopped: " + s.instead().instance() + ", since " + s.instead().why());
            case Running.Stopped s -> "stopped: " + s.made().instance() + ", " + s.made().why();
            case Running.Refused r -> "refused: " + r.why();
        };
    }

    /** What came of asking to share something, or giving it up. */
    public static String of(Owners.Outcome outcome) {
        return switch (outcome) {
            case Owners.Asked a -> "asked, as " + of(a.open().proposal(), a.open().standing());
            case Owners.Left l -> "recorded: " + l.how().team() + " doesn't use " + l.made().instance() + " any more";
            case Owners.GivenUp g -> "given up: " + g.made().instance() + (g.asked().isEmpty()
                    ? "\n    nobody else uses it, so " + g.made().owner() + " can stop it"
                    : "\n    " + g.made().owner() + " keeps it until " + Shares.day(g.how().until()) + ", unless somebody takes it over"
                            + g.asked().stream().map(o -> "\nasked, as " + of(o.proposal(), o.standing()))
                                    .collect(java.util.stream.Collectors.joining()));
            case Owners.Refused r -> "refused: " + r.why();
        };
    }

    /** Who else uses something that runs, and whether it was given up. */
    public static String also(java.util.List<String> words) {
        return lines(words);
    }

    /** One thing that runs: what it is, where, and whose. */
    public static String of(Made made) {
        return made.instance() + "\n    made from " + made.recipe() + ", for " + made.owner() + "\n    at " + made.where();
    }

    /** One thing that runs, with what is newer than what it was made from. */
    public static String of(Running.OutOfDate old) {
        return of(old.made()) + lines(old.newer().why()) + lines(old.newer().waiting());
    }

    /** What came of trying to put something in its place. */
    public static String of(Making.Again again) {
        return again.proposed() != null ? "proposed, as " + of(again.proposed().proposal(), again.proposed().standing())
                : again.ready() != null ? again.ready() + " is approved for it, and has to be started" : again.why();
    }

    private static String lines(java.util.List<String> all) {
        return all.stream().map(l -> "\n    " + l.replace("\n", "\n    ")).collect(java.util.stream.Collectors.joining());
    }
}
