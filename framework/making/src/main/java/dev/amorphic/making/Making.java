package dev.amorphic.making;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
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
import dev.amorphic.catalogue.RecipesOfParts;
import dev.amorphic.concierge.Accept;
import dev.amorphic.concierge.Answer;
import dev.amorphic.concierge.Concierge;
import dev.amorphic.concierge.Request;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Turns a no into a proposal (spec 09, sections 4 and 6). It asks the Concierge. If nothing running suits, and the caller
 * will accept something new, it looks for a recipe, has it tested, and proposes it to the people it concerns: whoever asked,
 * who would own it, and the owner of the module, which would be open to others. When both have agreed, the filled recipe is
 * written in the catalogue. Nothing is ever started here.
 */
public final class Making {

    /** The kind of proposal this makes. */
    public static final String KIND = "make";

    private final Concierge concierge;
    private final CatalogueSource catalogue;
    private final Tests tests;
    private final Approvals approvals;
    private final Path wanted;
    private final Clock clock;

    /**
     * @param concierge one that reads the recipes in {@code catalogue}
     * @param catalogue where a filled recipe is written; it has to take changes from {@link Approvals#GOVERNOR}
     * @param decisions the record of who agreed to what
     * @param wanted    the file that whatever is proposed is kept in, one line each
     */
    public Making(Concierge concierge, CatalogueSource catalogue, Tests tests, Decisions decisions, Path wanted, Clock clock) {
        this.concierge = Objects.requireNonNull(concierge);
        this.catalogue = Objects.requireNonNull(catalogue);
        this.tests = Objects.requireNonNull(tests);
        this.approvals = new Approvals(Objects.requireNonNull(decisions), clock, null);
        this.wanted = Objects.requireNonNull(wanted);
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
        Optional<Address> ready = no.couldBe().stream().map(Answer.Suggestion::ready).filter(Objects::nonNull).findFirst();
        if (ready.isPresent() && accept.reaches(Accept.KNOWN)) {
            CatalogueCopy now = catalogue.listing();
            FilledRecipe filled = now.recipesOfParts().filled(ready.get());
            Wanted.Terms terms = terms(filled, now);
            return new Reply.Ready(no, ready.get(), terms.needs(), terms.starts());
        }
        if (accept.reaches(Accept.NEW)) {
            return propose(no);
        }
        List<String> next = new ArrayList<>();
        no.couldBe().forEach(s -> next.add("it could be " + s.inWords()));
        no.further().ifPresent(f -> next.add("to have that, ask again and accept " + f.word()));
        return new Reply.No(no, next);
    }

    /** The first thing that could be made and passes its test, or why nothing does. */
    private Reply propose(Answer.NoMatch no) {
        List<Answer.Suggestion> possible = no.couldBe().stream().filter(s -> s.recipe() != null).toList();
        if (possible.isEmpty()) {
            return new Reply.No(no, no.couldBe().stream().map(s -> "it could be " + s.inWords()
                    + ", but nobody has written a recipe for that").toList());
        }
        String by = no.request().caller();
        if (by == null || by.isBlank() || isTheSystem(by)) {
            return new Reply.No(no, List.of("whoever asks for something new would own it, so it has to be somebody, by name"));
        }
        List<String> why = new ArrayList<>();
        for (Answer.Suggestion s : possible) {
            CatalogueCopy now = catalogue.listing();
            RecipesOfParts recipes = now.recipesOfParts();
            Map<String, Address> with = Map.of(recipes.recipe(s.recipe()).front().work(), s.worker());
            Optional<Wanted> before = latest().stream().filter(w -> isFor(w, s.recipe(), with)).findFirst();
            if (before.isPresent()) {
                Optional<Decision> against = declined(before.get());
                if (against.isPresent()) {
                    why.add(before.get().name() + " was turned down by " + against.get().approver() + ": " + against.get().why());
                    continue;
                }
                Optional<Proposal> open = proposal(before.get(), now);
                if (open.isPresent()) {
                    return proposed(open.get());
                }
            }
            FilledRecipe filled = recipes.fill(s.recipe(), with);
            Tests.Tested tested = tests.run(filled);
            if (!tested.passed()) {
                why.add(s.recipe() + " with " + s.worker() + " was tried, and isn't proposed: " + tested.words());
                continue;
            }
            before.ifPresent(this::askAgain);
            Wanted.Terms terms = terms(filled, now);
            Wanted line = new Wanted(Wanted.SCHEMA, clock.instant(), before.map(Wanted::by).orElse(by),
                    no.request().wanted().toString(), s.asked(), before.map(Wanted::name).orElseGet(() -> name(s, recipes).toString()),
                    s.recipe().toString(), text(with), terms.owner(), terms.needs(), terms.starts(), tested.words(),
                    List.copyOf(tested.untold()));
            JsonLines.append(wanted, line);
            return proposed(proposal(line, now).orElseThrow());
        }
        return new Reply.No(no, why);
    }

    /** Everything that is proposed now, oldest first. One whose module was withdrawn, or whose terms changed, isn't. */
    public synchronized List<Open> proposals() {
        CatalogueCopy now = catalogue.listing();
        return latest().stream().filter(w -> declined(w).isEmpty()).flatMap(w -> proposal(w, now).stream())
                .map(p -> new Open(p, approvals.standing(p))).toList();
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
        CatalogueChange change = p.changes().getFirst();
        return switch (catalogue.append(Approvals.GOVERNOR, p.subject(), change.aspects(), change.note())) {
            case FileCatalogue.Refused r -> new Approvals.Answer.Refused("everybody has agreed, but " + p.subject()
                    + " couldn't be written: " + r.reason() + ". Agree again once that is put right");
            case FileCatalogue.Added a -> new Approvals.Answer.Complete(p, approvals.made(p, Approvals.GOVERNOR,
                    "everybody it concerns agreed", null, List.of(change.catalogue() + " change " + a.position()), null));
        };
    }

    /** Takes back an approval of {@code id}, while somebody else still has to agree. */
    public synchronized Approvals.Answer withdraw(String id, String by, String as, String why) {
        return approvals.withdraw(id, proposals().stream().map(Open::proposal).toList(), by, as, why, null);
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

    private static Optional<Approvals.Answer.Refused> notAPerson(String by, String doing) {
        if (by == null || by.isBlank()) {
            return Optional.of(new Approvals.Answer.Refused("say who you are, to " + doing + " something"));
        }
        return isTheSystem(by) ? Optional.of(new Approvals.Answer.Refused("the system proposed it, so it can't " + doing
                + " it as well")) : Optional.empty();
    }

    private static boolean isTheSystem(String by) {
        return same(by, Approvals.GOVERNOR);
    }

    private static boolean same(String one, String other) {
        return one.strip().equalsIgnoreCase(other.strip());
    }

    private Reply proposed(Proposal p) {
        return new Reply.Proposed(p, approvals.standing(p));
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
        String over = "rest".equals(w.asked()) ? "over REST" : "with an envelope";
        List<String> evidence = new ArrayList<>(List.of("the same questions, asked both ways: " + w.tested(),
                "it needs " + w.needs(), w.starts()));
        JsonNodeFactory json = JsonNodeFactory.instance;
        ObjectNode with = json.objectNode();
        w.with().forEach(with::put);
        Map<String, JsonNode> aspects = new LinkedHashMap<>();
        aspects.put(Aspects.ABOUT, json.objectNode().put("description", work + ", asked " + over + "."));
        aspects.put(Aspects.FILLS, json.objectNode().put("recipe", w.recipe()).set("with", with));
        CatalogueChange change = new CatalogueChange(catalogue.address().toString(), w.name(), aspects,
                "Asked for by " + w.by() + ".", null, "adds " + w.name());
        return new Proposal(name.name() + "-" + name.version().orElseThrow(), KIND, name,
                w.by() + " asked for " + w.wanted() + ", " + over + ", and nothing running can answer", evidence,
                Approvers.every(concerned(w, work, over)), List.of(change), json.objectNode().put("recipe", w.recipe()), true);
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
        Address template = filled.recipe().template();
        String starts = now.catalogue().templates().stream().filter(t -> t.address().equals(template)).findFirst()
                .map(Making::upTo).orElse("nobody has said how long it may take to start");
        return new Wanted.Terms(filled.filled().get(filled.recipe().front().work()).owner(), filled.room().inWords(), starts);
    }

    private static String upTo(Catalogue.Template t) {
        Duration d = Duration.parse(t.starting().path("deadline").path("give-up").asText());
        List<String> words = new ArrayList<>();
        count(d.toHours(), "hour", words);
        count(d.toMinutesPart(), "minute", words);
        count(d.toSecondsPart(), "second", words);
        return "it may take up to " + String.join(" and ", words) + " to start";
    }

    private static void count(long how, String many, List<String> into) {
        if (how > 0) {
            into.add(how + " " + many + (how == 1 ? "" : "s"));
        }
    }

    private static Map<String, String> text(Map<String, Address> with) {
        Map<String, String> text = new LinkedHashMap<>();
        with.forEach((part, version) -> text.put(part, version.toString()));
        return text;
    }

    /** A name that nothing has yet: {@code pkg:recipe/larder-over-rest@1.0}, and then 1.1 for the next larder. */
    private Address name(Answer.Suggestion s, RecipesOfParts recipes) {
        Map<Address, Address> taken = new LinkedHashMap<>();
        recipes.addresses().forEach(a -> taken.put(a, recipes.filling(a)
                .map(f -> f.with().get(recipes.recipe(f.recipe()).front() == null ? "" : recipes.recipe(f.recipe()).front().work()))
                .orElse(null)));
        latest().forEach(w -> taken.putIfAbsent(Address.parse(w.name()), Address.parse(w.with().values().iterator().next())));
        String last = s.worker().name().substring(s.worker().name().lastIndexOf('/') + 1);
        String name = last + "-" + s.recipe().name();
        boolean anothers = taken.entrySet().stream().filter(t -> t.getKey().name().equals(name)).anyMatch(t -> t.getValue() == null
                || !t.getValue().kind().equals(s.worker().kind()) || !t.getValue().name().equals(s.worker().name()));
        String free = anothers ? s.worker().kind().replace('.', '-') + "-" + name : name;
        return taken.keySet().stream().filter(a -> a.name().equals(free)).map(a -> a.version().orElseThrow())
                .max(java.util.Comparator.naturalOrder()).map(v -> Address.of("recipe", free).at(v.part(0) + "." + (v.part(1) + 1)))
                .orElse(Address.of("recipe", free).at("1.0"));
    }
}
