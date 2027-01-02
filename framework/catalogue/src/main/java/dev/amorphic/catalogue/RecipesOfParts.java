package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/**
 * The recipes of parts a catalogue has (spec 05, section 51), and what happens when one is filled. A recipe either says what
 * it {@code needs}, with some of its parts left open, or it {@code fills} another. What fills a part is checked before
 * anything is made, and everything that is wrong with it is said at once.
 */
public final class RecipesOfParts {

    private final Map<Address, Entry> entries;

    private RecipesOfParts(Map<Address, Entry> entries) {
        this.entries = Collections.unmodifiableMap(new LinkedHashMap<>(entries));
    }

    /** The recipes in {@code entries}, with the versions they name. Of two entries for one address, the later counts. */
    public static RecipesOfParts of(Collection<Entry> entries) {
        Map<Address, Entry> byAddress = new LinkedHashMap<>();
        entries.forEach(e -> byAddress.put(e.address(), e));
        return new RecipesOfParts(byAddress);
    }

    /** A catalogue with no recipes. */
    public static RecipesOfParts none() {
        return new RecipesOfParts(Map.of());
    }

    /** Every recipe that says what it needs, withdrawn or not. Those that only fill one of these aren't here. */
    public List<RecipeOfParts> all() {
        return entries.values().stream().filter(e -> e.kind() == Aspects.Kind.RECIPE && has(e, Aspects.NEEDS))
                .map(RecipesOfParts::read).toList();
    }

    /** The address of every recipe, of either sort, withdrawn or not. */
    public List<Address> addresses() {
        return entries.values().stream().filter(e -> e.kind() == Aspects.Kind.RECIPE).map(Entry::address).toList();
    }

    /** Which recipe is filled, and with what. */
    public record Filling(Address recipe, Map<String, Address> with) {}

    /** What {@code recipe} fills, or empty if it says what it needs instead. */
    public Optional<Filling> filling(Address recipe) {
        Entry e = entry(recipe);
        return has(e, Aspects.FILLS) ? Optional.of(new Filling(fills(e), with(e))) : Optional.empty();
    }

    /**
     * A recipe that would put something in front of a version.
     *
     * @param ready the recipe that is filled with that version already, which somebody approved; null if there is none
     */
    public record InFront(Address recipe, Address ready) {}

    /**
     * What a recipe that fills another would let somebody reach.
     *
     * @param work   the version that does the work
     * @param access how it is called
     */
    public record Behind(Address work, Catalogue.Access access) {}

    /**
     * What is behind the front of {@code recipe}, and how it is called. Empty if there is no such recipe here, if it doesn't
     * say, if {@code caller} may not have it, or if it couldn't be made now, as when one of its parts was withdrawn.
     */
    public Optional<Behind> behind(Address recipe, String caller) {
        Entry e = entries.get(recipe);
        if (e == null || e.kind() != Aspects.Kind.RECIPE || !has(e, Aspects.FILLS) || !has(e, Aspects.ACCESS)
                || !allows(recipe, caller) || !allows(fills(e), caller)) {
            return Optional.empty();
        }
        try {
            FilledRecipe filled = filled(recipe);
            return Optional.of(new Behind(filled.parts().get(filled.recipe().front().work()),
                    Catalogue.access(body(e, Aspects.ACCESS))));
        } catch (IllegalArgumentException cantBeMadeNow) {
            return Optional.empty();
        }
    }

    /** The template that {@code recipe} names, or that the one it fills does. Empty if neither does, or it isn't here. */
    public Optional<Address> template(Address recipe) {
        Entry e = entries.get(recipe);
        if (e == null || e.kind() != Aspects.Kind.RECIPE) {
            return Optional.empty();
        }
        return has(e, Aspects.FILLS) ? template(fills(e)) : Optional.ofNullable(template(e));
    }

    /**
     * The recipes that would let {@code version} be asked in the way {@code asked}, and that {@code caller} may have. A
     * recipe that the version doesn't fit, or that can't be followed now, isn't one of them. The newest version comes first.
     */
    public List<InFront> inFrontOf(Address version, String asked, String caller) {
        List<InFront> found = new ArrayList<>();
        for (RecipeOfParts r : all()) {
            if (r.front() == null || !r.front().asked().equals(asked) || !allows(r.address(), caller)) {
                continue;
            }
            Map<String, Address> with = Map.of(r.front().work(), version);
            try {
                fill(r.address(), with);
            } catch (IllegalArgumentException doesntFit) {
                continue;
            }
            Filling filling = new Filling(r.address(), with);
            found.add(new InFront(r.address(), addresses().stream().filter(a -> filling(a).filter(filling::equals).isPresent())
                    .filter(a -> gone(entries.get(a)).isEmpty() && allows(a, caller)).findFirst().orElse(null)));
        }
        found.sort(Comparator.comparing(f -> f.recipe().version().orElseThrow(), Comparator.reverseOrder()));
        return found;
    }

    private boolean allows(Address recipe, String caller) {
        Entry e = entries.get(recipe);
        return !has(e, Aspects.VISIBILITY)
                || Catalogue.visibility(body(e, Aspects.VISIBILITY)).allows(caller, Visibility.Use.SERVE);
    }

    /** What {@code recipe} needs. One that fills another has nothing of its own to say. */
    public RecipeOfParts recipe(Address recipe) {
        Entry e = entry(recipe);
        if (!has(e, Aspects.NEEDS)) {
            throw new IllegalArgumentException(recipe + " doesn't say what it needs"
                    + (has(e, Aspects.FILLS) ? ": it fills " + fills(e) : ""));
        }
        return read(e);
    }

    /** The recipe at {@code address}, ready to follow, or why it can't be followed now. */
    public FilledRecipe filled(Address address) {
        Entry e = entry(address);
        if (!has(e, Aspects.FILLS)) {
            return fill(address, Map.of());
        }
        List<String> faults = new ArrayList<>(gone(e));
        FilledRecipe filled = null;
        try {
            filled = fill(fills(e), with(e));
        } catch (IllegalArgumentException why) {
            faults.add(why.getMessage());
        }
        if (!faults.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", faults));
        }
        return filled;
    }

    /** {@code recipe} with {@code with} in the parts it left open, or every reason why they don't fit. */
    public FilledRecipe fill(Address recipe, Map<String, Address> with) {
        RecipeOfParts r = recipe(recipe);
        List<String> faults = new ArrayList<>(gone(entry(recipe)));
        Map<String, Address> parts = new LinkedHashMap<>();
        Map<String, FilledRecipe.Module> filled = new LinkedHashMap<>();
        r.parts().forEach((name, part) -> {
            Address chosen = part.open() ? with.get(name) : part.is();
            if (chosen == null) {
                faults.add(recipe + " leaves its " + name + " open, and nothing was chosen (it can be " + part.wanted() + ")");
                return;
            }
            parts.put(name, chosen);
            if (!part.open()) {
                faults.addAll(standing(chosen));
                return;
            }
            List<String> why = misfit(chosen, part);
            if (why.isEmpty()) {
                filled.put(name, module(entries.get(chosen)));
            }
            why.forEach(w -> faults.add(w + ", so it can't be the " + name + " of " + recipe));
        });
        new TreeSet<>(with.keySet()).stream().filter(name -> !r.open().contains(name))
                .forEach(name -> faults.add(recipe + " leaves no part open called " + name));
        if (!faults.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", faults));
        }
        Room room = r.room();
        for (FilledRecipe.Module m : filled.values()) {
            room = room.and(m.room());
        }
        return new FilledRecipe(r, parts, filled, room);
    }

    /**
     * Refuses an entry that isn't a recipe of parts. {@code added} is for one that is new, which has to work today: what it
     * names is there, and fits. Later one of its parts may be withdrawn, and the recipe is still on record.
     */
    void check(Entry e, boolean added) {
        boolean needs = has(e, Aspects.NEEDS);
        if (needs == has(e, Aspects.FILLS)) {
            throw new IllegalArgumentException("a recipe of parts says what it '" + Aspects.NEEDS + "', or which one it '"
                    + Aspects.FILLS + "', from the start and not both");
        }
        if (needs && owner(e).isEmpty()) {
            throw new IllegalArgumentException(e.address() + " says what it needs, so somebody has to own it");
        }
        if (!needs && has(e, Aspects.TEMPLATE)) {
            throw new IllegalArgumentException(e.address() + " takes as long to start as " + fills(e)
                    + " says, so it names no template of its own");
        }
        if (has(e, Aspects.FRONT)) {
            checkFront(e, needs);
        }
        if (has(e, Aspects.ACCESS)) {
            checkAccess(e, needs);
        }
        Address template = template(e);
        if (template != null && !entries.containsKey(template)) {
            throw new IllegalArgumentException("there is no " + template + " here");
        }
        if (!added) {
            return;
        }
        if (needs) {
            List<String> faults = new ArrayList<>();
            read(e).parts().values().stream().filter(p -> !p.open()).forEach(p -> {
                faults.addAll(standing(p.is()));
                faults.addAll(deprecated(p.is()));
            });
            if (!faults.isEmpty()) {
                throw new IllegalArgumentException(String.join("; ", faults));
            }
        } else {
            fill(fills(e), with(e));
            List<String> old = with(e).values().stream().flatMap(v -> deprecated(v).stream()).toList();
            if (!old.isEmpty()) {
                throw new IllegalArgumentException(String.join("; ", old));
            }
        }
    }

    /** Why nothing new should be made from {@code version}, though what was made from it may carry on. */
    private List<String> deprecated(Address version) {
        return specOf(version).map(spec -> body(spec, Aspects.LIFECYCLE).path("deprecated")).filter(d -> !d.isMissingNode())
                .map(d -> List.of(version + " was built for " + CatalogueLog.bare(version) + ", which is deprecated ("
                        + d.path("why").asText() + "): use " + d.path("use").asText())).orElse(List.of());
    }

    /** The specification that {@code version} was built for, if it has an entry. */
    private Optional<Entry> specOf(Address version) {
        return version.version().isEmpty() ? Optional.empty()
                : Optional.ofNullable(entries.get(CatalogueLog.bare(version))).filter(s -> s.kind() == Aspects.Kind.SPEC);
    }

    /** Only one with nothing left open can say how it is called, and it has to be in the way that its front is asked. */
    private void checkAccess(Entry e, boolean needs) {
        RecipeOfParts.Front front = needs ? null : recipe(fills(e)).front();
        if (front == null) {
            throw new IllegalArgumentException(e.address() + " says how it is called, which only a recipe that fills one with"
                    + " a front can");
        }
        String speaks = Catalogue.access(body(e, Aspects.ACCESS)).speaks();
        if (!speaks.equals(front.asked())) {
            throw new IllegalArgumentException(e.address() + " says that it is called with " + speaks + ", and " + fills(e)
                    + " has a front for " + front.asked());
        }
    }

    private static void checkFront(Entry e, boolean needs) {
        if (!needs) {
            throw new IllegalArgumentException(e.address() + " puts in front what " + fills(e) + " says, so it doesn't say it too");
        }
        RecipeOfParts r = read(e);
        RecipeOfParts.Part front = r.parts().get(r.front().part());
        RecipeOfParts.Part work = r.parts().get(r.front().work());
        if (front == null || front.open()) {
            throw new IllegalArgumentException(e.address() + " has to say exactly which version its " + r.front().part()
                    + " is, since that goes in front");
        }
        if (work == null || !work.open()) {
            throw new IllegalArgumentException(e.address() + " has a front for its " + r.front().work()
                    + ", so it has to leave that part open");
        }
    }

    /** Why {@code version} doesn't fit a part left open; nothing if it does. */
    private List<String> misfit(Address version, RecipeOfParts.Part part) {
        List<String> why = new ArrayList<>(standing(version));
        Entry e = entries.get(version);
        if (e == null || e.kind() != Aspects.Kind.VERSION) {
            return why;
        }
        part.any().forEach((qualifier, wanted) -> {
            String has = version.qualifiers().get(qualifier);
            if (!wanted.equals(has)) {
                why.add(version + (has == null ? " doesn't say its " + qualifier + ", which has to be " + wanted
                        : " has " + qualifier + "=" + has + " and not " + qualifier + "=" + wanted));
            }
        });
        if (!has(e, Aspects.MODULE)) {
            why.add(version + " isn't a module: nothing says how to use it in another program");
        }
        if (contract(e).isMissingNode()) {
            why.add(version + " doesn't say what it answers");
        }
        if (owner(e).isEmpty()) {
            why.add(version + " has no owner, and somebody has to agree to a new way of reaching it");
        }
        return why;
    }

    /** Why {@code version} can't be used in anything new; nothing if it can. */
    private List<String> standing(Address version) {
        Entry e = entries.get(version);
        if (e == null) {
            return List.of("there is no " + version + " here");
        }
        return e.kind() == Aspects.Kind.VERSION ? gone(e) : List.of(version + " is a " + e.kind().label()
                + " and not a version of something");
    }

    private List<String> gone(Entry e) {
        JsonNode lifecycle = body(e, Aspects.LIFECYCLE);
        List<String> why = new ArrayList<>();
        if (!lifecycle.path("withdrawn").asText().isBlank()) {
            why.add(e.address() + " is withdrawn (" + lifecycle.path("withdrawn").asText() + ")");
        }
        specOf(e.address()).map(spec -> body(spec, Aspects.LIFECYCLE).path("withdrawn").asText()).filter(w -> !w.isBlank())
                .ifPresent(w -> why.add(e.address() + " was built for " + CatalogueLog.bare(e.address())
                        + ", which is withdrawn (" + w + ")"));
        if (!lifecycle.path("planned").asText().isBlank()) {
            why.add(e.address() + " isn't built yet (" + lifecycle.path("planned").asText() + ")");
        }
        return why;
    }

    private Entry entry(Address recipe) {
        Entry e = entries.get(recipe);
        if (e == null || e.kind() != Aspects.Kind.RECIPE) {
            throw new IllegalArgumentException(recipe.kind().equals("recipe") ? "there is no " + recipe + " here"
                    : recipe + " isn't a recipe of parts");
        }
        return e;
    }

    private static RecipeOfParts read(Entry e) {
        JsonNode needs = body(e, Aspects.NEEDS);
        Map<String, RecipeOfParts.Part> parts = new LinkedHashMap<>();
        needs.path("parts").properties().forEach(p -> {
            JsonNode is = p.getValue().get("is");
            Map<String, String> any = new LinkedHashMap<>();
            p.getValue().path("any").properties().forEach(q -> any.put(q.getKey(), q.getValue().asText()));
            parts.put(p.getKey(), is == null ? new RecipeOfParts.Part(null, any)
                    : new RecipeOfParts.Part(Address.parse(is.asText()), null));
        });
        return new RecipeOfParts(e.address(), body(e, Aspects.ABOUT).path("description").asText(), owner(e).orElse(null), parts,
                Room.of(needs.path("room")), template(e), front(e));
    }

    /** What a module answers: its own contract, or its specification's. */
    private JsonNode contract(Entry e) {
        Entry spec = entries.get(CatalogueLog.bare(e.address()));
        return body(has(e, Aspects.CONTRACT) || spec == null || spec.kind() != Aspects.Kind.SPEC ? e : spec,
                Aspects.CONTRACT);
    }

    private FilledRecipe.Module module(Entry e) {
        JsonNode module = body(e, Aspects.MODULE);
        Map<String, String> settings = new LinkedHashMap<>();
        module.path("settings").properties().forEach(s -> settings.put(s.getKey(), s.getValue().asText()));
        return new FilledRecipe.Module(e.address(), owner(e).orElseThrow(),
                Address.parse(contract(e).path("request").asText()), module.path("starts").asText(), settings,
                Room.of(module.path("room")));
    }

    /** A recipe says its owner beside its description, and a version in an aspect of its own. */
    private static Optional<String> owner(Entry e) {
        String name = e.kind() == Aspects.Kind.RECIPE ? body(e, Aspects.ABOUT).path("owner").asText()
                : body(e, Aspects.OWNER).path("name").asText();
        return name.isBlank() ? Optional.empty() : Optional.of(name);
    }

    private static Address template(Entry e) {
        return has(e, Aspects.TEMPLATE) ? Address.parse(body(e, Aspects.TEMPLATE).path("name").asText()) : null;
    }

    private static RecipeOfParts.Front front(Entry e) {
        JsonNode front = body(e, Aspects.FRONT);
        return has(e, Aspects.FRONT) ? new RecipeOfParts.Front(front.path("part").asText(), front.path("for").asText(),
                front.path("asked").asText()) : null;
    }

    private static Address fills(Entry e) {
        return Address.parse(body(e, Aspects.FILLS).path("recipe").asText());
    }

    private static Map<String, Address> with(Entry e) {
        Map<String, Address> with = new LinkedHashMap<>();
        body(e, Aspects.FILLS).path("with").properties()
                .forEach(w -> with.put(w.getKey(), Address.parse(w.getValue().asText())));
        return with;
    }

    private static boolean has(Entry e, String aspect) {
        return e.aspects().containsKey(aspect);
    }

    private static JsonNode body(Entry e, String aspect) {
        Aspect a = e.aspects().get(aspect);
        return a == null ? com.fasterxml.jackson.databind.node.MissingNode.getInstance() : a.body();
    }
}
