package dev.amorphic.making;

import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
import dev.amorphic.approval.Decisions;
import dev.amorphic.approval.Proposal;
import dev.amorphic.catalogue.CatalogueSource;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Sharing what was started, handing it over and giving it up (spec 09, section 9). Each of these is asked of one team, and one
 * person there answers. Nothing here starts or stops anything.
 */
public final class Owners {

    /** The two kinds of proposal this makes. */
    public static final String SHARE = "share";
    public static final String HAND_OVER = "hand-over";

    /** What came of asking to share something, or of giving it up. */
    public sealed interface Outcome {}

    /** Its owner has to answer. */
    public record Asked(Making.Open open) implements Outcome {}

    /**
     * Its owner doesn't need it any more. It goes on running.
     *
     * @param asked those who use it, each of whom is asked to take it over; empty if nobody does
     */
    public record GivenUp(Made made, Share how, List<Making.Open> asked) implements Outcome {}

    /** Somebody who shared it doesn't use it any more. */
    public record Left(Made made, Share how) implements Outcome {}

    public record Refused(String why) implements Outcome {}

    private final Making making;
    private final CatalogueSource catalogue;
    private final Shares shares;
    private final Approvals approvals;
    private final Path dir;
    private final Clock clock;

    /**
     * @param decisions the record of who agreed to what
     * @param dir       where the record of what was started is kept
     */
    public Owners(Making making, CatalogueSource catalogue, Decisions decisions, Path dir, Clock clock) {
        this.making = Objects.requireNonNull(making);
        this.catalogue = Objects.requireNonNull(catalogue);
        this.shares = new Shares(dir, clock);
        this.approvals = new Approvals(decisions, clock, null);
        this.dir = Objects.requireNonNull(dir);
        this.clock = Objects.requireNonNull(clock);
    }

    /** {@code by} asks whether {@code team} may use {@code instance} too. */
    public Outcome share(Address instance, String by, String team, String why) {
        String as = team != null ? team : by;
        return about(instance, by, "ask to share", why, "say what for, so that its owner can decide", made -> {
            if (made.owner().equals(as)) {
                return new Refused(as + " owns it already");
            }
            Optional<Made> own = shares.own(made, as);
            if (own.isPresent()) {
                return new Refused(as + " has one of its own already, " + own.get().instance());
            }
            Optional<Share> before = shares.standing(made, as);
            if (before.isPresent()) {
                switch (before.get().happened()) {
                    case Share.SHARED -> {
                        return new Refused(as + " may use it already");
                    }
                    case Share.ASKED -> {
                        return new Refused(as + " has asked already, and " + made.owner() + " hasn't answered yet");
                    }
                    default -> { }
                }
            }
            // Somebody else may think differently, once it is theirs.
            Optional<String> no = shares.refused(made, as);
            if (no.isPresent()) {
                return new Refused(made.owner() + " has said no: " + no.get());
            }
            Share asked = line(Share.ASKED, made, as, by, as, why, null);
            shares.add(asked);
            return new Asked(open(sharing(made, asked)));
        });
    }

    /**
     * {@code team} doesn't need {@code instance} any more. If it is the owner, whoever else uses it is asked to take it over, and
     * until somebody does, the owner keeps it until a day.
     *
     * @param until the day from which its owner may stop it, although others still use it; null if nobody does
     */
    public Outcome giveUp(Address instance, String by, String team, String why, LocalDate until) {
        String as = team != null ? team : by;
        return about(instance, by, "give up", why, "say why, so that whoever uses it can be told", made -> {
            List<String> users = shares.users(made);
            if (!made.owner().equals(as)) {
                if (!users.contains(as)) {
                    return new Refused(as + " doesn't use it, and it belongs to " + made.owner());
                }
                if (until != null) {
                    return new Refused("it belongs to " + made.owner() + ", who is the one to say how long it is kept");
                }
                Share left = line(Share.LEFT, made, as, by, as, why, null);
                shares.add(left);
                return new Left(made, left);
            }
            if (!users.isEmpty()) {
                if (until == null || !until.isAfter(LocalDate.now(clock))) {
                    return new Refused(Shares.and(users) + (users.size() == 1 ? " uses" : " use")
                            + " it too, so say until when you will keep it: a day after today");
                }
                Optional<LocalDate> before = shares.givenUp(made).map(Share::until).filter(until::isBefore);
                if (before.isPresent()) {
                    return new Refused(Shares.and(users) + (users.size() == 1 ? " was" : " were") + " told that it is kept until "
                            + Shares.day(before.get()) + ", so it can't be sooner");
                }
            }
            Share up = line(Share.GIVEN_UP, made, as, by, as, why, users.isEmpty() ? null : until);
            shares.add(up);
            return new GivenUp(made, up, handingOver(made).stream().map(this::open).toList());
        });
    }

    /** What is asked of somebody now: to share what is theirs, or to take over what they use. */
    public List<Making.Open> proposals() {
        List<Proposal> all = new ArrayList<>();
        for (Made made : shares.all()) {
            shares.asked(made).forEach(a -> all.add(sharing(made, a)));
            all.addAll(handingOver(made));
        }
        return all.stream().map(this::open).toList();
    }

    /** Whether {@code id} is one of these, and not a recipe that was proposed. */
    public boolean has(String id) {
        return find(id).isPresent();
    }

    /** {@code by} agrees to {@code id}, and it is done at once: one approval settles it. */
    public Approvals.Answer approve(String id, String by, String as) {
        return answered(id, by, as, "agree to", p -> approvals.carryOut(id, List.of(p), by, as, agreed -> {
            Made made = shares.made(p.subject().toString()).orElseThrow();
            if (SHARE.equals(p.kind())) {
                String team = p.details().get("team").asText();
                shares.add(line(Share.SHARED, made, team, by, as, p.why(), null));
                return List.of(team + " may use " + made.instance() + " too");
            }
            making.handOver(Address.parse(made.recipe()), made.owner(), as);
            Made.add(dir, made.handedTo(as, by, clock.instant()));
            shares.add(line(Share.LEFT, made, as, by, as, "it is theirs now", null));
            return List.of(as + " owns " + made.instance() + " now, and pays for it");
        }));
    }

    /** {@code by} says no to {@code id}, for {@code why}. */
    public Approvals.Answer decline(String id, String by, String as, String why) {
        if (why == null || why.isBlank()) {
            return new Approvals.Answer.Refused("say why, so that whoever asked can be told");
        }
        return answered(id, by, as, "turn down", p -> {
            Made made = shares.made(p.subject().toString()).orElseThrow();
            Approvals.Answer answer = approvals.decline(id, List.of(p), by, as, why);
            shares.add(line(SHARE.equals(p.kind()) ? Share.REFUSED : Share.NOT_TAKEN, made, p.details().get("team").asText(), by, as,
                    why, null));
            return answer;
        });
    }

    private Approvals.Answer answered(String id, String by, String as, String doing, Function<Proposal, Approvals.Answer> what) {
        Optional<Approvals.Answer.Refused> nobody = Making.notAPerson(by, doing);
        if (nobody.isPresent()) {
            return nobody.get();
        }
        Optional<Proposal> found = find(id);
        if (found.isEmpty()) {
            return new Approvals.Answer.Refused("nothing is proposed as " + id + " now");
        }
        Proposal p = found.get();
        String asked = ((Approvers.Every) p.approvers()).names().getFirst();
        if (!asked.equals(as)) {
            return new Approvals.Answer.Refused(id + " is for " + asked + " to answer, and not for " + as);
        }
        if (Making.same(by, p.details().get("by").asText())) {
            return new Approvals.Answer.Refused(by + " asked, so somebody else has to answer");
        }
        return what.apply(p);
    }

    private Optional<Proposal> find(String id) {
        return proposals().stream().map(Making.Open::proposal).filter(p -> p.id().equals(id)).findFirst();
    }

    private Making.Open open(Proposal p) {
        // Where it stands is in the record of who uses what, since the same thing may be asked again of a new owner.
        String asked = ((Approvers.Every) p.approvers()).names().getFirst();
        return new Making.Open(p, new Approvals.Standing(List.of(), List.of(asked), List.of(), false));
    }

    private Proposal sharing(Made made, Share asked) {
        List<String> users = shares.users(made);
        return proposal(SHARE, made, "with", asked.team(), asked.by(), asked.team() + " would like to use " + made.instance() + ": "
                + asked.why(), List.of(users.isEmpty() ? "nobody else uses it yet" : "it is shared with " + Shares.and(users)),
                new Approvers.Owner(made.owner(), List.of("owns it, and would go on paying for it",
                        "more calls would come to it, and they may hold private details that yours don't")));
    }

    private List<Proposal> handingOver(Made made) {
        return shares.givenUp(made).map(up -> shares.couldTakeOver(made).stream().map(team -> proposal(HAND_OVER, made, "to", team,
                up.by(), made.owner() + " doesn't need " + made.instance() + " any more: " + up.why(), costs(made, up),
                new Approvers.Owner(team, List.of("uses it, and would own it and pay for it")))).toList()).orElse(List.of());
    }

    private List<String> costs(Made made, Share up) {
        List<String> costs = new ArrayList<>();
        try {
            costs.add("it needs " + catalogue.listing().recipesOfParts().filled(Address.parse(made.recipe())).room().inWords());
        } catch (IllegalArgumentException e) {
            costs.add("it can't be made again as it is: " + e.getMessage());
        }
        costs.add(up.until() == null ? "nobody has said how long it will be kept"
                : "if nobody takes it over, it may be stopped from " + Shares.day(up.until()));
        return costs;
    }

    private static Proposal proposal(String kind, Made made, String word, String team, String by, String why, List<String> evidence,
            Approvers.Owner owner) {
        Address instance = Address.parse(made.instance());
        return new Proposal(kind + "-" + instance.name() + "-" + word + "-" + team, kind, instance, why, evidence,
                Approvers.every(List.of(owner)), List.of(), com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode()
                        .put("team", team).put("by", by), false);
    }

    private Outcome about(Address instance, String by, String doing, String why, String sayWhy, Function<Made, Outcome> what) {
        if (by == null || by.isBlank()) {
            return new Refused("say who you are, to " + doing + " something");
        }
        if (Making.isTheSystem(by)) {
            return new Refused("the system doesn't " + doing + " anything: a person does");
        }
        if (why == null || why.isBlank()) {
            return new Refused(sayWhy);
        }
        return shares.made(instance.toString()).map(what)
                .orElseGet(() -> new Refused("nothing called " + instance + " was started here and still runs"));
    }

    private Share line(String happened, Made made, String team, String by, String as, String why, LocalDate until) {
        return new Share(Share.SCHEMA, clock.instant(), happened, made.instance(), team, by, as, why, until);
    }
}
