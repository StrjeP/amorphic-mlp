package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.envelope.Quality;
import dev.amorphic.expectation.Asked;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.expectation.OpenExpectations;
import dev.amorphic.expectation.OpenExpectations.Opening;
import dev.amorphic.expectation.OpenExpectations.Standing;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import dev.amorphic.pipeline.steps.TeamSteps;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What the shops owe us (act 3, slice 0): a file each, every night. Without this nobody knows that one is missing, since
 * whatever files there are pass every check. Once they are asked ({@link #start}), each night's files are expected like
 * anything else that others do, and Intake holds a night until they are all in.
 */
public final class Shops {

    static final Address FILES = Address.parse("pkg:outcome/shops-files@1.0");
    /** What a message that says when a file will come is called, after its night. */
    private static final String WORD = "-word.csv";

    private final FileCatalogue published;
    private final Deliveries deliveries;
    private final OpenExpectations open;
    private final Outsiders outsiders;
    private final DatasetStore store;
    private final Path env;

    Shops(FileCatalogue published, Deliveries deliveries, OpenExpectations open, Outsiders outsiders, DatasetStore store,
            Path env) {
        this.published = published;
        this.deliveries = deliveries;
        this.open = open;
        this.outsiders = outsiders;
        this.store = store;
        this.env = env;
    }

    /** @param already whether they had been asked before, so nothing was published now */
    public record Started(boolean already, List<String> shops, List<String> changes) {}

    /** Asks every shop for its file each night from now on, and has the report's specification say that it is held. */
    public synchronized Started start() {
        if (published.current().entries().stream().noneMatch(e -> e.address().name().equals(Books.SALES))) {
            throw new IllegalArgumentException("start the books first: nothing follows what is owed until then");
        }
        List<String> changes = new ArrayList<>();
        JsonNode file;
        try {
            file = new ObjectMapper(new YAMLFactory()).readTree(Files.readString(env.resolve("shops.yaml")));
            changes.addAll(Books.publish(published, file));
        } catch (IOException e) {
            throw new UncheckedIOException("can't read shops.yaml", e);
        }
        report(file.path("report")).ifPresent(changes::add);
        return new Started(changes.isEmpty(), owed().stream().map(o -> o.asked().of()).toList(), changes);
    }

    /** Has the report's entry say that it is held while a file is missing, and that it rests on them, unless it does. */
    private Optional<String> report(JsonNode says) {
        Address serving = deliveries.servingRecipe();
        Entry entry = published.current().entries().stream().filter(e -> e.address().equals(serving)).findFirst().orElseThrow();
        Map<String, JsonNode> aspects = new java.util.LinkedHashMap<>();
        JsonNode terms = entry.aspects().get("expectation").body();
        if (Expectation.read(terms).unhappy().stream().noneMatch(a -> a.word().equals(says.path("unhappy").asText()))) {
            ObjectNode held = terms.deepCopy();
            held.withArray("unhappy").add(says.path("unhappy").asText());
            aspects.put("expectation", held);
        }
        if (!entry.aspects().containsKey("rests")) {
            aspects.put("rests", says.path("rests"));
        }
        if (aspects.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(switch (published.append(Fixes.REPORTING, serving, aspects,
                "It rests on every shop's file, and is held while one is missing: late, and never short.")) {
            case FileCatalogue.Added a -> "change " + a.position() + ": " + serving
                    + ", which rests on them all and is held while one is missing";
            case FileCatalogue.Refused r -> throw new IllegalStateException("the catalogue refused " + serving + ": "
                    + r.reason());
        });
    }

    private List<BookList.AskedOf> owed() {
        return published.current().entries().stream().filter(e -> e.aspects().containsKey("asked"))
                .map(e -> new BookList.AskedOf(e, Asked.read(e.aspects().get("asked").body())))
                .filter(a -> FILES.equals(a.asked().serves())).toList();
    }

    private static String file(String night, String shop) {
        return "shops/" + night + "/" + Outsiders.slug(shop) + ".csv";
    }

    private static String id(BookList.AskedOf a, String night) {
        return OpenExpectations.id(a.entry().address(), night);
    }

    /** Takes {@code shop}'s file for {@code night} as one that hasn't come: for the demo, since every file is there. */
    public synchronized void withhold(String night, String shop) {
        if (owed().isEmpty()) {
            throw new IllegalArgumentException("nobody has asked the shops for their files yet, so nothing would notice");
        }
        if (owed().stream().noneMatch(a -> Outsiders.slug(a.asked().of()).equals(Outsiders.slug(shop)))) {
            throw new IllegalArgumentException("'" + shop + "' isn't one of the shops: "
                    + String.join(", ", owed().stream().map(a -> Outsiders.slug(a.asked().of())).toList()));
        }
        try {
            LocalDate.parse(night);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("'" + night + "' isn't a night: give a date, such as 2027-02-28");
        }
        if (expected(night)) {
            throw new IllegalArgumentException("the night of " + night + " has been run already");
        }
        store.withhold(file(night, shop));
    }

    private boolean expected(String night) {
        return open.standing(OpenExpectations.id(FILES, night), Instant.MAX).isPresent();
    }

    /** Opens what the shops owe for {@code night}, as it is about to be run, and takes in the files that are there. */
    synchronized void expect(String night) {
        List<BookList.AskedOf> owed = owed();
        if (owed.isEmpty()) {
            return;
        }
        Instant now = Deliveries.runStarts(night, null);
        Instant start = LocalDate.parse(night).atStartOfDay(Deliveries.ZONE).toInstant();
        Entry ours = published.current().entries().stream().filter(e -> e.address().equals(FILES)).findFirst().orElseThrow();
        String whole = OpenExpectations.id(FILES, night);
        Map<String, Table> here = here(night);
        if (here == null) {
            return; // no shop has anything for this night at all: there is nothing to run
        }
        open.open(new Opening(whole, FILES.toString(), null, ours.aspects().get("about").body().path("description").asText(),
                start, Deliveries.ZONE.getId(), ours.aspects().get("expectation").body(), null), now);
        for (BookList.AskedOf a : owed) {
            open.open(new Opening(id(a, night), a.entry().address().toString(), a.asked().of(), a.what(), start,
                    Deliveries.ZONE.getId(), a.entry().aspects().get("expectation").body(), whole), now);
            Table file = here.get(Outsiders.slug(a.asked().of()));
            boolean came = open.standing(id(a, night), Instant.MAX).orElseThrow().arrived() != null;
            if (file != null && !came) {
                arrived(a, night, file(night, a.asked().of()), file, now);
            }
        }
    }

    private String arrived(BookList.AskedOf a, String night, String what, Table file, Instant at) {
        String problem = TeamSteps.problem(file, Outsiders.slug(a.asked().of()) + ".csv");
        open.arrived(id(a, night), at, what, Quality.of(Quality.Fact.of(what, "complete", problem == null,
                Map.of("rows_checked", (long) file.size()))), problem);
        return problem;
    }

    /** The files that have come for {@code night}, by the shop each is from, or null if there are none to look for. */
    private Map<String, Table> here(String night) {
        Map<String, Table> out = new java.util.HashMap<>();
        try {
            store.landed("shops/" + night).forEach(f -> out.put(f.name().replaceFirst("[.]csv$", ""), f.table()));
        } catch (IllegalArgumentException e) {
            return null;
        }
        return out;
    }

    /** How many shops owe a file for {@code night}: none for one that was run before they were asked. */
    int owed(String night) {
        return expected(night) ? owed().size() : 0;
    }

    /** The shops that owe a file for {@code night} and haven't sent it. */
    List<String> missing(String night) {
        if (!expected(night)) {
            return List.of();
        }
        Set<String> here = here(night).keySet();
        return owed().stream().map(a -> a.asked().of()).filter(s -> !here.contains(Outsiders.slug(s))).toList();
    }

    /** When the last of {@code night}'s files so far came, or null if none has, or none was owed. */
    Instant lastCame(String night) {
        return open.standing(OpenExpectations.id(FILES, night), Instant.MAX).stream().flatMap(s -> s.parts().stream())
                .map(Standing::arrived).filter(java.util.Objects::nonNull).max(java.util.Comparator.naturalOrder()).orElse(null);
    }

    /** Takes in the files that have come late by {@code now}. Returns what came, to be said. */
    synchronized List<String> takeIn(Instant now) {
        List<String> out = new ArrayList<>();
        for (BookList.AskedOf a : owed()) {
            for (Outsiders.Came c : outsiders.from(a.asked().of())) {
                if (c.name().endsWith(WORD)) {
                    word(a, c, now).ifPresent(out::add);
                    continue;
                }
                String night = c.name().replaceFirst("[.]csv$", "");
                String what = "post/" + Outsiders.slug(a.asked().of()) + "/" + c.name();
                if (c.at().isAfter(now) || open.standing(id(a, night), now).isEmpty()
                        || open.events().stream().anyMatch(e -> e.expectation().equals(id(a, night)) && what.equals(e.arrived()))) {
                    continue;
                }
                String problem;
                try {
                    Table file = Table.parse(c.text(), c.name());
                    if (TeamSteps.problem(file, c.name()) == null) {
                        store.land(file(night, a.asked().of()), c.text()); // before it is recorded as here
                    }
                    problem = arrived(a, night, what, file, c.at());
                } catch (IllegalArgumentException e) {
                    problem = e.getMessage();
                    open.arrived(id(a, night), c.at(), what, Quality.of(Quality.Fact.of(what, "complete", false, Map.of())),
                            problem);
                }
                out.add(a.what() + " for " + Expectations.day(LocalDate.parse(night))
                        + (problem == null ? "" : ": refused, " + problem));
            }
        }
        return out;
    }

    /** Takes in what a shop says of when a late file will come. Returns it, the first time. */
    private Optional<String> word(BookList.AskedOf a, Outsiders.Came c, Instant now) {
        String id = id(a, c.name().substring(0, c.name().length() - WORD.length()));
        if (c.at().isAfter(now) || open.standing(id, now).isEmpty()) {
            return Optional.empty();
        }
        Instant coming;
        try {
            Table t = Table.parse(c.text(), c.name());
            coming = LocalDateTime.parse(t.rows().get(0).get(t.column("will come by"))).atZone(Deliveries.ZONE).toInstant();
        } catch (IllegalArgumentException | IndexOutOfBoundsException | DateTimeParseException e) {
            return Optional.empty(); // no word we can read is no word
        }
        String says = a.asked().of() + " says that its file will come by " + Network.when(coming);
        return open.willCome(id, c.at(), "post/" + Outsiders.slug(a.asked().of()) + "/" + c.name(), says, coming)
                ? Optional.of("word from " + a.asked().of() + ", that its file will come by " + Network.when(coming))
                : Optional.empty();
    }

    /** The nights held for a file, whose files are all here now: to be run. */
    List<String> ready(List<NightlyRuns.RunRecord> runs) {
        Map<String, NightlyRuns.RunRecord> latest = new java.util.TreeMap<>();
        Set<String> delivered = new LinkedHashSet<>();
        for (NightlyRuns.RunRecord r : runs) {
            latest.put(r.night(), r);
            if (r.dataset() != null) {
                delivered.add(r.night());
            }
        }
        return latest.values().stream().filter(r -> !delivered.contains(r.night()) && r.quality().stream()
                .anyMatch(f -> f.condition().equals(TeamSteps.EVERY_SHOP) && !f.held()))
                .map(NightlyRuns.RunRecord::night).filter(n -> missing(n).isEmpty()).toList();
    }

    /** Whether {@code s} is a night's files, or one of them, that all came in time: not worth saying once it is past. */
    static boolean uneventful(Standing s, LocalDate today) {
        return Address.parse(s.opening().outcome()).equals(FILES) && s.state() == Expectation.State.MET
                && s.parts().stream().allMatch(p -> p.arrived().isBefore(p.opening().chase()))
                && Expectations.day(s.opening().start()).isBefore(today.minusDays(1));
    }

    /** What the message asking for a late file says. */
    static String chasing(Opening o) {
        return "Your file for the night of " + Expectations.day(Expectations.day(o.start())) + " hasn't come.";
    }

    /** Whether {@code o} is a shop's file. */
    static boolean owes(Opening o) {
        return o.serves() != null && Address.parse(o.serves()).name().equals(FILES.name());
    }
}
