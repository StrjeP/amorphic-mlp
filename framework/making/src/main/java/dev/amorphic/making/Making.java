package dev.amorphic.making;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
import dev.amorphic.approval.Decision;
import dev.amorphic.approval.CatalogueChange;
import dev.amorphic.approval.Decision;
import dev.amorphic.approval.Decisions;
import dev.amorphic.approval.Proposal;
import dev.amorphic.catalogue.Aspects;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.CatalogueSource;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.catalogue.FilledRecipe;
import dev.amorphic.catalogue.RecipeOfParts;
import dev.amorphic.catalogue.RecipesOfParts;
import dev.amorphic.concierge.Accept;
import dev.amorphic.concierge.Answer;
import dev.amorphic.concierge.Concierge;
import dev.amorphic.concierge.Limits;
import dev.amorphic.concierge.Request;
import dev.amorphic.front.RestForm;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Turns a no into a proposal (spec 09, sections 4 and 6). It asks the Concierge. If nothing running suits, and the caller
 * will accept something new, it looks for a recipe, has it tested, and proposes it to the people it concerns: whoever asked,
 * who would own it, and the owner of the module, which would be open to others. When both have agreed, the filled recipe is
 * written in the catalogue. Nothing is ever started here.
 */
public final class Making {

    /** The kind of proposal this makes. */
    public static final String KIND = "make";

    /** The other kind: one more from a recipe that was approved before, for another team. */
    public static final String ANOTHER = "another";

    private final Concierge concierge;
    private final CatalogueSource catalogue;
    private final Tests tests;
    private final Decisions decisions;
    private final Approvals approvals;
    private final Path wanted;
    private final Path another;
    private final Shares shares;
    private final Clock clock;

    /**
     * @param concierge one that reads the recipes in {@code catalogue}
     * @param catalogue where a filled recipe is written; it has to take changes from {@link Approvals#GOVERNOR}
     * @param decisions the record of who agreed to what
     * @param wanted    the file that whatever is proposed is kept in, one line each; who may have another is kept beside it
     * @param shares    whose each thing that was started is
     */
    public Making(Concierge concierge, CatalogueSource catalogue, Tests tests, Decisions decisions, Path wanted, Shares shares, Clock clock) {
        this.concierge = Objects.requireNonNull(concierge);
        this.catalogue = Objects.requireNonNull(catalogue);
        this.tests = Objects.requireNonNull(tests);
        this.decisions = Objects.requireNonNull(decisions);
        this.approvals = new Approvals(decisions, clock, null);
        this.wanted = Objects.requireNonNull(wanted);
        this.another = wanted.resolveSibling("another.jsonl");
        this.shares = Objects.requireNonNull(shares);
        this.clock = Objects.requireNonNull(clock);
    }

    /** Something proposed, and who still has to agree. */
    public record Open(Proposal proposal, Approvals.Standing standing) {}

    /** Answers {@code request}, going no further than it will accept. */
    public synchronized Reply ask(Request request, Duration timeout) {
        return switch (concierge.ask(request, timeout)) {
            case Answer.Directions d -> new Reply.Use(d);
            case Answer.CannotTell c -> new Reply.CannotTell(c);
            case Answer.NoMatch n -> goOn(n);
        };
    }

    private Reply goOn(Answer.NoMatch no) {
        Accept accept = no.request().accept();
        if (no.request().only() != null) {
            return new Reply.No(no, onlyThere(no));
        }
        String caller = no.request().caller();
        // What would do, and is past one of the caller's limits.
        List<String> beyond = new ArrayList<>();
        for (Answer.Suggestion s : accept.reaches(Accept.KNOWN) ? no.couldBe() : List.<Answer.Suggestion>of()) {
            if (s.ready() == null) {
                continue;
            }
            List<String> owners = approved(s.ready()).stream().map(Approved::owner).toList();
            // Nobody else is running one that could be shared, so this team may have its own.
            boolean another = accept.reaches(Accept.NEW) && isSomebody(caller) && !owners.isEmpty() && !owners.contains(caller);
            List<String> over = over(no.request(), s.ready(), another || owners.contains(caller));
            if (over.isEmpty()) {
                return another ? anotherFor(no, s.ready(), "nothing running can answer") : ready(no, s.ready(), owners);
            }
            over.forEach(o -> beyond.add(s.ready() + " " + o));
        }
        List<String> hints = new ArrayList<>();
        for (Answer.RuledOut o : kept(no)) {
            Made made = keptFrom(o, caller).orElse(null);
            if (made == null) {
                continue;
            }
            Address recipe = Address.parse(made.recipe());
            boolean may = approved(recipe).stream().anyMatch(a -> a.owner().equals(caller));
            if (!may && (!isSomebody(caller) || shares.refused(made, caller).isEmpty())) {
                continue;
            }
            List<String> over = over(no.request(), recipe, true);
            if (!over.isEmpty()) {
                over.forEach(w -> hints.add("one of your own " + w));
            } else if (may) {
                if (accept.reaches(Accept.KNOWN)) {
                    return ready(no, recipe, List.of(caller));
                }
                hints.add(caller + " may start one of its own from " + recipe);
            } else {
                if (accept.reaches(Accept.NEW)) {
                    return anotherFor(no, recipe, made.owner() + " won't share " + made.instance() + ": "
                            + shares.refused(made, caller).get());
                }
                hints.add("to have one of your own, ask again and accept new");
            }
        }
        beyond.addAll(hints);
        if (accept.reaches(Accept.NEW)) {
            return propose(no, beyond);
        }
        List<String> next = new ArrayList<>(theirs(no));
        next.addAll(hints);
        List<Answer.Suggestion> within = new ArrayList<>();
        for (Answer.Suggestion s : no.couldBe()) {
            next.add("it could be " + s.inWords());
            List<String> over = over(no.request(), s);
            over.forEach(o -> next.add("that " + o));
            if (over.isEmpty()) {
                within.add(s);
            }
        }
        new Answer.NoMatch(no.request(), no.why(), no.others(), within, no.lookedAt(), no.warnings()).further()
                .ifPresent(f -> next.add("to have that, ask again and accept " + f.word()));
        return new Reply.No(no, next);
    }

    /**
     * Why nothing will do, for a caller that will only have it in one place. What is started runs on this computer, and nobody
     * says where that is. So nothing is offered: it might not be there, and then they couldn't be sent to it.
     */
    static List<String> onlyThere(Answer.NoMatch no) {
        List<String> next = new ArrayList<>(no.others().stream()
                .filter(o -> o.reason() == Answer.Reason.SOMEWHERE_ELSE || o.reason() == Answer.Reason.SOMEBODY_ELSES)
                .map(o -> o.version() + " " + o.why()).toList());
        if (!no.couldBe().isEmpty() || !no.others().isEmpty() && no.request().accept().reaches(Accept.KNOWN)) {
            next.add("anything new would run on this computer, and nobody can say whether that is in " + no.request().only());
        }
        return next;
    }

    /** What about {@code recipe} is past the caller's limits. If it would be somebody else's, only how long it takes counts. */
    private List<String> over(Request request, Address recipe, boolean theirOwn) {
        CatalogueCopy now = catalogue.listing();
        return over(request, now.recipesOfParts().filled(recipe), theirOwn, now);
    }

    /** What about making {@code s} is past the caller's limits. One that runs already takes nothing more. */
    private List<String> over(Request request, Answer.Suggestion s) {
        if (s.recipe() == null || s.ready() != null && s.where() != null) {
            return List.of();
        }
        if (s.ready() != null) {
            return over(request, s.ready(), approved(s.ready()).stream().anyMatch(a -> a.owner().equals(request.caller())));
        }
        CatalogueCopy now = catalogue.listing();
        RecipesOfParts recipes = now.recipesOfParts();
        return over(request, recipes.fill(s.recipe(), Map.of(recipes.recipe(s.recipe()).front().work(), s.worker())), true, now);
    }

    private static List<String> over(Request request, FilledRecipe filled, boolean theirOwn, CatalogueCopy now) {
        return (theirOwn ? request.limits() : request.limits().ofWaiting()).over(filled.room(), longest(filled, now));
    }

    private Reply ready(Answer.NoMatch no, Address recipe, List<String> owners) {
        CatalogueCopy now = catalogue.listing();
        Wanted.Terms terms = terms(now.recipesOfParts().filled(recipe), now);
        return new Reply.Ready(no, recipe, owners.contains(no.request().caller()) ? no.request().caller()
                : owners.isEmpty() ? null : Shares.and(owners), terms.needs(), terms.starts());
    }

    private Reply anotherFor(Answer.NoMatch no, Address recipe, String because) {
        String by = no.request().caller();
        String wanted = no.request().wanted().toString();
        return switch (another(recipe, by, wanted, by + " asked for " + wanted + ", " + over(no.request().speaks()) + ", and " + because,
                null)) {
            case ItCould c -> new Reply.Proposed(c.open().proposal(), c.open().standing());
            case ItCouldnt c -> new Reply.No(no, Stream.concat(theirs(no).stream(), Stream.of(c.why())).toList());
        };
    }

    /**
     * Proposes that {@code team} has one of its own from {@code recipe}, which was approved for somebody else. That was tested
     * then, so it isn't again.
     *
     * @param instead the filled recipe of what it would take the place of, or null
     */
    private Attempt another(Address recipe, String team, String asked, String because, Address instead) {
        CatalogueCopy now = catalogue.listing();
        Wanted.Terms terms = terms(now.recipesOfParts().filled(recipe), now);
        Wanted first = latest().stream().filter(w -> w.name().equals(recipe.toString())).findFirst().orElseThrow();
        Another line = new Another(Another.SCHEMA, clock.instant(), Another.ASKED, new Wanted(first.schema(), clock.instant(), team, asked,
                because, instead == null ? null : instead.toString(), first.asked(), first.name(), first.recipe(), first.with(),
                first.access(), first.called(), terms.owner(), terms.needs(), terms.starts(), first.tested(), first.untold()));
        Optional<Another> before = others().stream().filter(a -> a.key().equals(line.key())).findFirst();
        Proposal p = anotherProposal(line);
        if (approvals.standing(p).declined()) {
            Decision against = approvals.round(p).stream().filter(d -> Decision.DECLINED.equals(d.how())).findFirst().orElseThrow();
            return new ItCouldnt(p.id() + " was turned down by " + against.approver() + ": " + against.why());
        }
        if (before.isPresent() && isOpen(before.get(), now)) {
            p = anotherProposal(before.get());
            return new ItCould(new Open(p, approvals.standing(p)));
        }
        // What was agreed before was for other terms, or for one that somebody else has now.
        if (!approvals.standing(p).given().isEmpty()) {
            approvals.stopped(p, "it isn't what it was when it was agreed, so everybody is asked again", null);
        }
        JsonLines.append(another, line);
        return new ItCould(new Open(p, approvals.standing(p)));
    }

    /** The last line for each recipe and team, in the order they were first asked for. */
    private List<Another> others() {
        Map<String, Another> last = new LinkedHashMap<>();
        new JsonLines<>(another, Another.class).all().forEach(a -> last.put(a.key(), a));
        return List.copyOf(last.values());
    }

    /** Whether {@code a} waits for somebody, on the terms that they were shown. */
    private boolean isOpen(Another a, CatalogueCopy now) {
        try {
            return Another.ASKED.equals(a.happened())
                    && a.of().sameTerms(terms(now.recipesOfParts().filled(Address.parse(a.of().name())), now));
        } catch (IllegalArgumentException cantBeMadeNow) {
            return false;
        }
    }

    private Proposal anotherProposal(Another a) {
        Wanted w = a.of();
        Address name = Address.parse(w.name());
        List<String> evidence = new ArrayList<>(evidence(w));
        evidence.set(0, w.name() + " was tested before it was approved: " + w.tested());
        return new Proposal(ANOTHER + "-" + name.name() + "-" + name.version().orElseThrow() + "-for-" + w.by(), ANOTHER, name, w.why(),
                evidence, Approvers.every(concerned(w, String.join(" and ", w.with().values()), over(w.asked()))), List.of(),
                JsonNodeFactory.instance.objectNode().put("team", w.by()), false);
    }

    private static boolean isSomebody(String caller) {
        return caller != null && !caller.isBlank() && !isTheSystem(caller);
    }

    /** What would suit, but belongs to somebody else. */
    private static List<Answer.RuledOut> kept(Answer.NoMatch no) {
        return no.others().stream().filter(o -> o.reason() == Answer.Reason.SOMEBODY_ELSES).toList();
    }

    /**
     * The instance to answer {@code caller} about: one whose owner refused them, if there is one, whichever was named first.
     * Only those from the recipe of the one named first count, so nobody is offered an older recipe than there is.
     */
    private Optional<Made> keptFrom(Answer.RuledOut o, String caller) {
        List<Made> all = o.failed().stream().flatMap(i -> shares.made(i).stream()).toList();
        return all.stream().filter(m -> m.recipe().equals(all.getFirst().recipe()) && shares.refused(m, caller).isPresent()).findFirst()
                .or(() -> all.stream().findFirst());
    }

    private static List<String> theirs(Answer.NoMatch no) {
        return kept(no).stream().map(o -> o.version() + " " + o.why()).toList();
    }

    /**
     * The first thing that could be made, is within the caller's limits and passes its test; or why nothing does.
     *
     * @param beyond what would have done, and is past a limit
     */
    private Reply propose(Answer.NoMatch no, List<String> beyond) {
        List<Answer.Suggestion> possible = no.couldBe().stream().filter(s -> s.recipe() != null && s.ready() == null).toList();
        if (possible.isEmpty()) {
            return new Reply.No(no, Stream.of(theirs(no).stream(), beyond.stream(), no.couldBe().stream().filter(s -> s.recipe() == null)
                    .map(s -> "it could be " + s.inWords() + ", but nobody has written a recipe for that")).flatMap(s -> s).toList());
        }
        String by = no.request().caller();
        if (!isSomebody(by)) {
            return new Reply.No(no, List.of("whoever asks for something new would own it, so it has to be somebody, by name"));
        }
        List<String> why = new ArrayList<>(beyond);
        for (Answer.Suggestion s : possible) {
            List<String> over = over(no.request(), s);
            if (!over.isEmpty()) {
                // It isn't tried either, since they wouldn't have it.
                over.forEach(o -> why.add(s.worker() + ", made by following " + s.recipe() + ", " + o));
                continue;
            }
            RecipesOfParts recipes = catalogue.listing().recipesOfParts();
            Map<String, Address> with = Map.of(recipes.recipe(s.recipe()).front().work(), s.worker());
            switch (attempt(s.recipe(), with, by, no.request().wanted().toString(), by + " asked for " + no.request().wanted()
                    + ", " + over(s.asked()) + ", and nothing running can answer", null)) {
                case ItCould c -> {
                    return new Reply.Proposed(c.open().proposal(), c.open().standing());
                }
                case ItCouldnt c -> why.add(c.why());
            }
        }
        return new Reply.No(no, why);
    }

    private sealed interface Attempt {}

    /** It is proposed, by this or before. */
    private record ItCould(Open open) implements Attempt {}

    private record ItCouldnt(String why) implements Attempt {}

    /**
     * Tests {@code recipe} with {@code with} in it, and proposes it if it passes. If it is proposed already, nothing is
     * tested again.
     *
     * @param instead the filled recipe that it would take the place of, or null
     */
    private Attempt attempt(Address recipe, Map<String, Address> with, String by, String asked, String because, Address instead) {
        CatalogueCopy now = catalogue.listing();
        RecipesOfParts recipes = now.recipesOfParts();
        Optional<Wanted> before = latest().stream().filter(w -> isFor(w, recipe, with)).findFirst();
        if (before.isPresent()) {
            Optional<Decision> against = declined(before.get());
            if (against.isPresent()) {
                return new ItCouldnt(before.get().name() + " was turned down by " + against.get().approver() + ": "
                        + against.get().why());
            }
            Optional<Proposal> open = proposal(before.get(), now);
            if (open.isPresent()) {
                return new ItCould(new Open(open.get(), approvals.standing(open.get())));
            }
        }
        FilledRecipe filled = recipes.fill(recipe, with);
        Address work = with.get(filled.recipe().front().work());
        Tests.Tested tested = tests.run(filled);
        if (!tested.passed()) {
            return new ItCouldnt(recipe + " with " + work + " was tried, and isn't proposed: " + tested.words());
        }
        before.ifPresent(this::askAgain);
        Wanted.Terms terms = terms(filled, now);
        String speaks = filled.recipe().front().asked();
        JsonNode access = JsonNodeFactory.instance.objectNode().put("via", "envelope");
        String called = "with an envelope";
        if (Catalogue.Access.REST.equals(speaks)) {
            Address answers = filled.filled().get(filled.recipe().front().work()).answers();
            RestForm form = RestForm.of(answers, schema(answers));
            access = form.access(RestForm.path(work));
            called = "with " + form.inWords(RestForm.path(work));
        }
        Wanted line = new Wanted(Wanted.SCHEMA, clock.instant(), before.map(Wanted::by).orElse(by),
                before.map(Wanted::wanted).orElse(asked), before.map(Wanted::why).orElse(because),
                instead == null ? null : instead.toString(), speaks,
                before.map(Wanted::name).orElseGet(() -> name(work, recipe, recipes).toString()), recipe.toString(), text(with), access,
                called, terms.owner(), terms.needs(), terms.starts(), tested.words(), List.copyOf(tested.untold()));
        JsonLines.append(wanted, line);
        Proposal p = proposal(line, now).orElseThrow();
        return new ItCould(new Open(p, approvals.standing(p)));
    }

    /** The text of a schema in the catalogue. */
    String schema(Address address) {
        return catalogue.schema(address).chosen().orElseThrow(() -> new IllegalArgumentException("there is no " + address
                + " in the catalogue")).text();
    }

    /**
     * A recipe that was approved here.
     *
     * @param owner   who asked for it, and may start it
     * @param instead the filled recipe that it takes the place of, or null
     */
    public record Approved(Address recipe, String owner, Address instead) {}

    /** Each team that may have one from {@code recipe}; none if nobody approved it here, even if the catalogue has it. */
    public synchronized List<Approved> approved(Address recipe) {
        boolean made = decisions.all().stream().anyMatch(d -> Decision.MADE.equals(d.how()) && KIND.equals(d.kind())
                && recipe.equals(d.subject()));
        if (!made) {
            return List.of();
        }
        Map<String, Approved> all = new LinkedHashMap<>();
        Stream.concat(latest().stream(), others().stream().filter(a -> Another.APPROVED.equals(a.happened())).map(Another::of))
                .filter(w -> Address.parse(w.name()).equals(recipe)).forEach(w -> all.putIfAbsent(w.by(), new Approved(recipe, w.by(),
                        w.instead() == null ? null : Address.parse(w.instead()))));
        return List.copyOf(all.values());
    }

    /**
     * What has changed since something was made.
     *
     * @param why     what is out of date about it; empty if nothing is
     * @param waiting what is newer, and can't be used yet, with the reason
     * @param recipe  the recipe that would be followed now, and {@code with} what would fill it; null if none can be
     */
    public record Newer(List<String> why, List<String> waiting, Address recipe, Map<String, Address> with) {
        public Newer {
            why = List.copyOf(why);
            waiting = List.copyOf(waiting);
        }

        /** Whether there is something to put in its place. */
        public boolean replaceable() {
            return !why.isEmpty() && recipe != null;
        }
    }

    /**
     * What is newer than what {@code filled} was made from. A newer module counts once callers may be sent to it, and not
     * while it is on trial.
     *
     * @param owner whom it was made for
     */
    public synchronized Newer newer(Address filled, String owner, Duration timeout) {
        CatalogueCopy now = catalogue.listing();
        RecipesOfParts recipes = now.recipesOfParts();
        RecipesOfParts.Filling was = recipes.filling(filled).orElseThrow(() -> new IllegalArgumentException(filled
                + " doesn't fill a recipe"));
        RecipeOfParts.Front front = recipes.recipe(was.recipe()).front();
        Address module = was.with().get(front.work());
        List<String> why = new ArrayList<>();
        List<String> waiting = new ArrayList<>();
        try {
            recipes.filled(filled);
        } catch (IllegalArgumentException cantBeMadeNow) {
            why.add(cantBeMadeNow.getMessage());
        }

        Address work = module;
        for (Address newer : newerThan(module, now)) {
            Answer said = concierge.look(new Request(newer, owner), timeout);
            if (said instanceof Answer.Directions) {
                work = newer;
                why.add("it has " + module + " inside, and there is a " + newer);
                break;
            }
            waiting.add("there is a " + newer + ", but " + (said instanceof Answer.NoMatch n ? n.others().stream()
                    .filter(o -> o.version().equals(newer)).map(o -> "it " + o.why()).findFirst().orElse(n.why())
                    : "nobody can tell whether it is in use"));
        }
        Address recipe = null;
        for (RecipesOfParts.InFront r : recipes.inFrontOf(work, front.asked(), owner)) {
            if (r.recipe().name().equals(was.recipe().name()) && !newer(was.recipe(), r.recipe())) {
                recipe = r.recipe();
                break;
            }
        }
        if (recipe == null) {
            waiting.add("nothing can take its place yet");
            return new Newer(why, waiting, null, Map.of());
        }
        if (!recipe.equals(was.recipe())) {
            why.add("it was made from " + was.recipe() + ", and there is a " + recipe);
        }
        RecipeOfParts best = recipes.recipe(recipe);
        best.parts().values().stream().filter(p -> !p.open()).forEach(p -> newerThan(p.is(), now).stream().findFirst()
                .ifPresent(n -> waiting.add("there is a " + n + ", and no recipe uses it yet: that is for " + best.owner())));
        return new Newer(why, waiting, recipe, Map.of(best.front().work(), work));
    }

    /** Every version of the same thing that is higher, highest first. */
    private static List<Address> newerThan(Address version, CatalogueCopy now) {
        return now.catalogue().versions(version.name()).stream().filter(v -> !v.isPlanned() && !v.isWithdrawn()
                        && v.deprecated() == null)
                .map(Catalogue.Version::address).filter(a -> a.kind().equals(version.kind())
                        && a.qualifiers().equals(version.qualifiers()) && newer(a, version))
                .sorted(Comparator.comparing((Address a) -> a.version().orElseThrow()).reversed()).toList();
    }

    private static boolean newer(Address one, Address than) {
        return one.version().orElseThrow().compareTo(than.version().orElseThrow()) > 0;
    }

    /**
     * What came of trying to put something in the place of what is out of date.
     *
     * @param proposed what is proposed; null if nothing is
     * @param ready    the recipe that was approved for it already, and only has to be started; null if there is none
     * @param why      why neither, or null
     */
    public record Again(Open proposed, Address ready, String why) {}

    /** Tests what would take the place of {@code filled}, and proposes it to the same two as before. */
    public synchronized Again again(Address filled, String owner, Newer newer) {
        if (!newer.replaceable()) {
            return new Again(null, null, "there is nothing to put in its place");
        }
        RecipesOfParts recipes = catalogue.listing().recipesOfParts();
        RecipeOfParts.Front front = recipes.recipe(newer.recipe()).front();
        Address work = newer.with().get(front.work());
        Optional<Address> ready = recipes.inFrontOf(work, front.asked(), owner).stream()
                .filter(r -> r.recipe().equals(newer.recipe())).map(RecipesOfParts.InFront::ready).filter(Objects::nonNull)
                .filter(r -> !approved(r).isEmpty()).findFirst();
        if (ready.isPresent() && approved(ready.get()).stream().anyMatch(a -> a.owner().equals(owner))) {
            return new Again(null, ready.get(), null);
        }
        String asked = Address.of(work.kind(), work.name()).toString();
        String because = "it would take the place of " + filled + ": " + String.join("; ", newer.why());
        if (ready.isEmpty()) {
            CatalogueCopy now = catalogue.listing();
            Optional<Wanted> first = latest().stream().filter(w -> isFor(w, newer.recipe(), newer.with()) && !w.by().equals(owner)
                    && declined(w).isEmpty() && proposal(w, now).isPresent()).findFirst();
            if (first.isPresent()) {
                return new Again(null, null, first.get().name() + " is proposed for " + first.get().by() + ", and has to be approved"
                        + " before " + owner + " can have one too");
            }
        }
        return switch (ready.isPresent() ? another(ready.get(), owner, asked, because, filled)
                : attempt(newer.recipe(), newer.with(), owner, asked, because, filled)) {
            case ItCould c -> new Again(c.open(), null, null);
            case ItCouldnt c -> new Again(null, null, c.why());
        };
    }

    /**
     * What {@code from} has from {@code recipe} is {@code to}'s from now on, and so is whatever was wanted in its place. If
     * somebody has agreed to that and it isn't approved yet, everybody is asked again.
     */
    synchronized void handOver(Address recipe, String from, String to) {
        CatalogueCopy now = catalogue.listing();
        boolean first = false;
        for (Wanted w : latest()) {
            boolean itself = recipe.toString().equals(w.name());
            if (from.equals(w.by()) && (itself || recipe.toString().equals(w.instead()))) {
                first |= itself;
                if (proposal(w, now).isPresent()) {
                    askAgain(w);
                }
                JsonLines.append(wanted, w.wantedBy(to));
            }
        }
        for (Another a : others()) {
            boolean itself = recipe.toString().equals(a.of().name());
            // Only one is handed over, if they may have two.
            if (from.equals(a.of().by()) && !Another.HANDED_ON.equals(a.happened())
                    && (itself && !first || recipe.toString().equals(a.of().instead()))) {
                JsonLines.append(another, new Another(a.schema(), clock.instant(), a.happened(), a.of().wantedBy(to)));
                JsonLines.append(another, new Another(a.schema(), clock.instant(), Another.HANDED_ON, a.of()));
            }
        }
    }

    /** Everything that is proposed now, oldest first. One whose module was withdrawn, or whose terms changed, isn't. */
    public synchronized List<Open> proposals() {
        CatalogueCopy now = catalogue.listing();
        Stream<Open> first = latest().stream().filter(w -> declined(w).isEmpty()).flatMap(w -> proposal(w, now).stream())
                .map(p -> new Open(p, approvals.standing(p)));
        Stream<Open> more = others().stream().filter(a -> isOpen(a, now)).map(this::anotherProposal)
                .map(p -> new Open(p, approvals.standing(p))).filter(o -> !o.standing().declined());
        return Stream.concat(first, more).toList();
    }

    /**
     * Agrees to {@code id}, for the one who asked or for the module's owner. When everybody has, the filled recipe is written
     * in the catalogue.
     *
     * @param by who is agreeing, by name; it takes two people if it concerns two teams
     * @param as whom they answer for; null to answer for themselves
     */
    public synchronized Approvals.Answer approve(String id, String by, String as) {
        Optional<Approvals.Answer.Refused> nobody = notAPerson(by, "agree to");
        if (nobody.isPresent()) {
            return nobody.get();
        }
        Optional<Open> found = find(id);
        if (found.isEmpty()) {
            return new Approvals.Answer.Refused("nothing is proposed as " + id + " now");
        }
        Proposal p = found.get().proposal();
        // Everybody may have agreed already, if it couldn't be written then.
        if (!found.get().standing().complete()) {
            if (found.get().standing().given().stream().anyMatch(g -> same(g.by(), by))) {
                return new Approvals.Answer.Refused(by + " has already agreed, and somebody else has to as well");
            }
            Approvals.Answer answer = approvals.approve(id, List.of(p), by, as, null);
            if (!(answer instanceof Approvals.Answer.Complete)) {
                return answer;
            }
        }
        if (ANOTHER.equals(p.kind())) {
            Another asked = others().stream().filter(a -> anotherProposal(a).id().equals(id)).findFirst().orElseThrow();
            JsonLines.append(another, new Another(asked.schema(), clock.instant(), Another.APPROVED, asked.of()));
            return new Approvals.Answer.Complete(p, approvals.made(p, Approvals.GOVERNOR, "everybody it concerns agreed", null,
                    List.of(asked.of().by() + " may have one of its own from " + p.subject()), null));
        }
        CatalogueChange change = p.changes().getFirst();
        return switch (catalogue.append(Approvals.GOVERNOR, p.subject(), change.aspects(), change.note())) {
            case FileCatalogue.Refused r -> new Approvals.Answer.Refused("everybody has agreed, but " + p.subject()
                    + " couldn't be written: " + r.reason() + ". Agree again once that is put right");
            case FileCatalogue.Added a -> new Approvals.Answer.Complete(p, approvals.made(p, Approvals.GOVERNOR,
                    "everybody it concerns agreed", null, List.of(change.catalogue() + " change " + a.position()), null));
        };
    }

    /**
     * Takes back an approval of {@code id}, while somebody else still has to agree. Anybody who answers for the same team may, and
     * the proposal goes on waiting for that team.
     */
    public synchronized Approvals.Answer withdraw(String id, String by, String as, String why) {
        Optional<Approvals.Answer.Refused> nobody = notAPerson(by, "take back an answer to");
        if (nobody.isPresent()) {
            return nobody.get();
        }
        if (why == null || why.isBlank()) {
            return new Approvals.Answer.Refused("say why, since it is kept with the answer");
        }
        Optional<Open> found = find(id);
        if (found.isEmpty()) {
            return new Approvals.Answer.Refused(decisions.all().stream().anyMatch(d -> id.equals(d.proposal()) && Decision.MADE.equals(d.how()))
                    ? "everybody agreed to " + id + ", and it is done, so it can't be taken back"
                    : "nothing is proposed as " + id + " now");
        }
        String team = as != null ? as : by;
        if (found.get().standing().given().stream().noneMatch(g -> team.equals(g.as() != null ? g.as() : g.by()))) {
            return new Approvals.Answer.Refused(team + " hasn't agreed to " + id + ", so there is nothing to take back");
        }
        return approvals.withdraw(id, List.of(found.get().proposal()), by, as, why, null);
    }

    /** Turns {@code id} down, for {@code why}. Anybody who would have to agree may, and it isn't proposed again. */
    public synchronized Approvals.Answer decline(String id, String by, String as, String why) {
        Optional<Approvals.Answer.Refused> nobody = notAPerson(by, "turn down");
        if (nobody.isPresent()) {
            return nobody.get();
        }
        if (why == null || why.isBlank()) {
            return new Approvals.Answer.Refused("say why, so that whoever asked can be told");
        }
        Optional<Open> found = find(id);
        if (found.isEmpty()) {
            return new Approvals.Answer.Refused("nothing is proposed as " + id + " now");
        }
        Proposal p = found.get().proposal();
        List<String> concerned = ((Approvers.Every) p.approvers()).names();
        if (!concerned.contains(as != null ? as : by)) {
            return new Approvals.Answer.Refused(id + " concerns " + String.join(" and ", concerned) + ", and "
                    + (as != null ? as : by) + " isn't one of them");
        }
        return approvals.decline(id, List.of(p), by, as, why);
    }

    private Optional<Open> find(String id) {
        return proposals().stream().filter(o -> o.proposal().id().equals(id)).findFirst();
    }

    static Optional<Approvals.Answer.Refused> notAPerson(String by, String doing) {
        if (by == null || by.isBlank()) {
            return Optional.of(new Approvals.Answer.Refused("say who you are, to " + doing + " something"));
        }
        return isTheSystem(by) ? Optional.of(new Approvals.Answer.Refused("the system proposed it, so it can't " + doing
                + " it as well")) : Optional.empty();
    }

    static boolean isTheSystem(String by) {
        return same(by, Approvals.GOVERNOR);
    }

    static boolean same(String one, String other) {
        return one.strip().equalsIgnoreCase(other.strip());
    }

    /** What was agreed so far was for other terms, so it has to be asked for again. */
    private void askAgain(Wanted was) {
        Proposal p = proposal(was);
        if (!approvals.standing(p).given().isEmpty()) {
            approvals.stopped(p, "it isn't what it was when it was agreed, so everybody is asked again", null);
        }
    }

    /** The last line about each filled recipe, in the order they were first asked for. */
    private List<Wanted> latest() {
        Map<String, Wanted> latest = new LinkedHashMap<>();
        new JsonLines<>(wanted, Wanted.class).all().forEach(w -> latest.put(w.name(), w));
        return List.copyOf(latest.values());
    }

    private boolean isFor(Wanted w, Address recipe, Map<String, Address> with) {
        return w.recipe().equals(recipe.toString()) && w.with().equals(text(with))
                && !catalogue.listing().recipesOfParts().addresses().contains(Address.parse(w.name()));
    }

    /** Who turned it down, if somebody did. */
    private Optional<Decision> declined(Wanted w) {
        Proposal p = proposal(w);
        return !approvals.standing(p).declined() ? Optional.empty()
                : approvals.round(p).stream().filter(d -> Decision.DECLINED.equals(d.how())).findFirst();
    }

    /** {@code w} as a proposal, if it can still be made as it was shown, and hasn't been. */
    private Optional<Proposal> proposal(Wanted w, CatalogueCopy now) {
        RecipesOfParts recipes = now.recipesOfParts();
        if (recipes.addresses().contains(Address.parse(w.name()))) {
            return Optional.empty();
        }
        try {
            Map<String, Address> with = new LinkedHashMap<>();
            w.with().forEach((part, version) -> with.put(part, Address.parse(version)));
            return w.sameTerms(terms(recipes.fill(Address.parse(w.recipe()), with), now)) ? Optional.of(proposal(w))
                    : Optional.empty();
        } catch (IllegalArgumentException cantBeMadeNow) {
            return Optional.empty();
        }
    }

    private Proposal proposal(Wanted w) {
        Address name = Address.parse(w.name());
        String work = String.join(" and ", w.with().values());
        String over = over(w.asked());
        JsonNodeFactory json = JsonNodeFactory.instance;
        ObjectNode with = json.objectNode();
        w.with().forEach(with::put);
        Map<String, JsonNode> aspects = new LinkedHashMap<>();
        aspects.put(Aspects.ABOUT, json.objectNode().put("description", work + ", asked " + over + "."));
        aspects.put(Aspects.FILLS, json.objectNode().put("recipe", w.recipe()).set("with", with));
        aspects.put(Aspects.ACCESS, w.access());
        CatalogueChange change = new CatalogueChange(catalogue.address().toString(), w.name(), aspects,
                "Asked for by " + w.by() + "." + (w.instead() == null ? "" : " It takes the place of " + w.instead() + "."), null,
                "adds " + w.name());
        return new Proposal(name.name() + "-" + name.version().orElseThrow(), KIND, name,
                w.why(), evidence(w),
                Approvers.every(concerned(w, work, over)), List.of(change), json.objectNode().put("recipe", w.recipe()).put("team", w.by()), true);
    }

    private static List<String> evidence(Wanted w) {
        return List.of("the same questions, asked both ways: " + w.tested(), "it would be asked " + w.called(), "it needs " + w.needs(),
                w.starts());
    }

    private static String over(String asked) {
        return Catalogue.Access.REST.equals(asked) ? "over REST" : "with an envelope";
    }

    /** Two reasons to be asked. If the module's own team wants it, they have both. */
    private static List<Approvers.Owner> concerned(Wanted w, String work, String over) {
        String owns = "would own what is made from it, and pay for it";
        String opens = "owns " + work + ", which anybody who can reach this could ask " + over
                + ". Nothing checks who is asking";
        String all = w.untold().isEmpty() ? opens : opens + ", and they aren't told its " + String.join(", ", w.untold());
        return w.by().equals(w.owner()) ? List.of(new Approvers.Owner(w.by(), List.of(owns, all)))
                : List.of(new Approvers.Owner(w.by(), List.of(owns)), new Approvers.Owner(w.owner(), List.of(all)));
    }

    private static Wanted.Terms terms(FilledRecipe filled, CatalogueCopy now) {
        String starts = longest(filled, now).map(Making::upTo).orElse("nobody has said how long it may take to start");
        return new Wanted.Terms(filled.filled().get(filled.recipe().front().work()).owner(), filled.room().inWords(), starts);
    }

    /** How long one made from {@code filled} may take to start, if anybody has said. */
    static Optional<Duration> longest(FilledRecipe filled, CatalogueCopy now) {
        return now.catalogue().templates().stream().filter(t -> t.address().equals(filled.recipe().template())).findFirst()
                .map(t -> Duration.parse(t.starting().path("deadline").path("give-up").asText()));
    }

    private static String upTo(Duration d) {
        return "it may take up to " + Limits.inWords(d) + " to start";
    }

    private static Map<String, String> text(Map<String, Address> with) {
        Map<String, String> text = new LinkedHashMap<>();
        with.forEach((part, version) -> text.put(part, version.toString()));
        return text;
    }

    /** A name that nothing has yet: {@code pkg:recipe/larder-over-rest@1.0}, and then 1.1 for the next larder. */
    private Address name(Address work, Address recipe, RecipesOfParts recipes) {
        Map<Address, Address> taken = new LinkedHashMap<>();
        recipes.addresses().forEach(a -> taken.put(a, recipes.filling(a)
                .map(f -> f.with().get(recipes.recipe(f.recipe()).front() == null ? "" : recipes.recipe(f.recipe()).front().work()))
                .orElse(null)));
        latest().forEach(w -> taken.putIfAbsent(Address.parse(w.name()), Address.parse(w.with().values().iterator().next())));
        String name = work.name().substring(work.name().lastIndexOf('/') + 1) + "-" + recipe.name();
        boolean anothers = taken.entrySet().stream().filter(t -> t.getKey().name().equals(name)).anyMatch(t -> t.getValue() == null
                || !t.getValue().kind().equals(work.kind()) || !t.getValue().name().equals(work.name()));
        String free = anothers ? work.kind().replace('.', '-') + "-" + name : name;
        return taken.keySet().stream().filter(a -> a.name().equals(free)).map(a -> a.version().orElseThrow())
                .max(Comparator.naturalOrder()).map(v -> Address.of("recipe", free).at(v.part(0) + "." + (v.part(1) + 1)))
                .orElse(Address.of("recipe", free).at("1.0"));
    }
}
