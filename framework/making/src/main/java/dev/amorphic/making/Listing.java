package dev.amorphic.making;

import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
import dev.amorphic.approval.Proposal;

/** The replies and the proposals in words, for a person to read. */
public final class Listing {

    private Listing() {}

    public static String of(Reply reply) {
        return switch (reply) {
            case Reply.Use u -> "use " + u.directions().version()
                    + (u.directions().where() == null ? "" : " at " + u.directions().where()) + ": " + u.directions().why();
            case Reply.CannotTell c -> "can't tell: " + c.answer().why();
            case Reply.No n -> "no: " + n.answer().why() + lines(n.next());
            case Reply.Ready r -> "not running, but " + r.recipe() + " is approved, and you may start it\n    it needs " + r.needs()
                    + "\n    " + r.starts();
            case Reply.Proposed p -> "proposed, as " + of(p.proposal(), p.standing());
        };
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

    private static String lines(java.util.List<String> all) {
        return all.stream().map(l -> "\n    " + l.replace("\n", "\n    ")).collect(java.util.stream.Collectors.joining());
    }
}
