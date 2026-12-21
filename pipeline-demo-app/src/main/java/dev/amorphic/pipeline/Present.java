package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.expectation.Asked;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.expectation.OpenExpectations;
import dev.amorphic.expectation.OpenExpectations.Standing;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * How things stand on the latest morning, as a graph of what rests on what (act 2, slice 6): the outcomes, each expectation
 * open or over, the books on every shelf and in the month's figures, and the people outside. Made from the records each
 * time it is asked for, and stored nowhere.
 *
 * <p>It is in NetworkX's node-link form, and the questions are asked of it by a tool that knows nothing of books
 * ({@code amorphic-systems/present}), which says what the words on its nodes and edges mean.
 */
final class Present {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;
    private static final String BREAKS = "breaks";
    private static final String GOES_ON = "goes-on";
    private static final String DONE = "done";

    private final FileCatalogue published;
    private final OpenExpectations open;
    private final Shelves shelves;
    private final BookList list;
    private final Books books;
    private final Expectations expectations;
    private final KeptSales kept;
    private final DatasetStore store;
    private final Links links;

    Present(FileCatalogue published, OpenExpectations open, Shelves shelves, BookList list, Books books, Expectations expectations,
            DeliveryLog log, DatasetStore store, Links links) {
        this.published = published;
        this.open = open;
        this.shelves = shelves;
        this.list = list;
        this.books = books;
        this.expectations = expectations;
        this.kept = new KeptSales(log);
        this.store = store;
        this.links = links;
    }

    /** The graph as it is made: nodes by their id, and an edge between two of them once. */
    private static final class Graph {
        final Map<String, ObjectNode> nodes = new LinkedHashMap<>();
        final Map<List<String>, ObjectNode> edges = new LinkedHashMap<>();

        ObjectNode node(String id, String kind, String label) {
            return nodes.computeIfAbsent(id, k -> F.objectNode().put("id", id).put("kind", kind).put("label", label));
        }

        void rests(String source, String target, String gone, String note) {
            ObjectNode e = F.objectNode().put("source", source).put("target", target).put("gone", gone);
            if (note != null) {
                e.put("note", note);
            }
            edges.putIfAbsent(List.of(source, target), e);
        }

        /** Without edges to what isn't there, such as an outcome nobody has asked for yet. */
        ObjectNode json(String now) {
            ObjectNode out = F.objectNode().put("directed", true).put("multigraph", false);
            ObjectNode graph = out.putObject("graph").put("now", now);
            graph.putObject("kinds").put("shelf", "On the shelves").put("expectation", "Expected").put("data", "Worked out from it")
                    .put("outcome", "Made again and again");
            nodes.values().forEach(out.putArray("nodes")::add);
            var all = out.putArray("edges");
            edges.values().stream().filter(e -> nodes.containsKey(e.path("source").asText())
                    && nodes.containsKey(e.path("target").asText())).forEach(all::add);
            return out;
        }
    }

    private static String who(String name) {
        return "who/" + Outsiders.slug(name);
    }

    private static String capital(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    ObjectNode graph() {
        String day = expectations.view(null).day();
        if (day == null) {
            throw new IllegalArgumentException("there has been no morning yet: start the books, and run a night");
        }
        Instant now = Expectations.lookedAt(LocalDate.parse(day));
        Graph g = new Graph();
        outcomes(g);
        LocalDate night = books.nights().stream().map(n -> LocalDate.parse(n.night())).max(LocalDate::compareTo)
                .orElse(LocalDate.parse(day));
        String month = month(g, YearMonth.from(night));
        expected(g, now, month, YearMonth.from(night));
        items(g, now);
        return g.json("on the morning of " + Expectations.day(LocalDate.parse(day)));
    }

    /** What we make again and again, and what each is worked out from: the catalogue's word, and {@code uses.yaml}'s. */
    private void outcomes(Graph g) {
        JsonNode uses = links.uses();
        g.node("who/the-shops", "who", "The shops");
        for (Entry e : published.current().entries()) {
            if (!e.address().kind().equals("outcome")) {
                continue;
            }
            String id = "outcome/" + e.address().name();
            String about = e.aspects().get("about").body().path("description").asText();
            g.node(id, "outcome", uses.path(id).path("called").asText(about)).put("standing", true);
            if (e.aspects().containsKey("asked")) {
                Asked asked = Asked.read(e.aspects().get("asked").body());
                g.node(who(asked.of()), "who", capital(asked.of()));
                g.rests(id, who(asked.of()), BREAKS, null);
                if (asked.serves() != null) {
                    // A dearer place to buy is only for when the first can't do it all.
                    boolean spare = e.address().name().equals("quick-order");
                    g.rests("outcome/" + asked.serves().name(), id, spare ? GOES_ON : BREAKS,
                            spare ? "with nowhere else to buy in a hurry" : null);
                }
            }
        }
        uses.properties().forEach(u -> {
            if (!u.getKey().startsWith("outcome/")) {
                g.node(u.getKey(), u.getKey().substring(0, u.getKey().indexOf('/')), u.getValue().path("called").asText());
            }
            for (JsonNode use : u.getValue().path("uses")) {
                String note = use.path(GOES_ON).asText(null);
                g.rests(u.getKey(), use.path("of").asText(), note == null ? BREAKS : GOES_ON, note);
            }
        });
        links.all().forEach((name, rests) -> rests.on().forEach(on -> g.rests("outcome/" + name, "outcome/" + on.outcome().name(),
                on.needed() ? BREAKS : GOES_ON, on.goesOn())));
    }

    /** The month's sales by book so far, and each book in them. */
    private String month(Graph g, YearMonth month) {
        String id = "data/sales-by-book/" + month;
        Map<String, Integer> copies = new TreeMap<>();
        for (Delivery d : kept.nights(month).values()) {
            Table t = store.read(d.dataset().stored()).table();
            t.rows().forEach(r -> copies.merge(r.get(t.column("item")), Integer.parseInt(r.get(t.column("sold")))
                    - Integer.parseInt(r.get(t.column("returned"))), Integer::sum));
        }
        boolean whole = kept.missing(month).isEmpty();
        g.node(id, "data", Vat.name(month) + "'s sales by book" + (whole ? "" : ", so far"));
        g.rests(id, "outcome/" + Books.SALES, whole ? DONE : BREAKS, null);
        copies.forEach((item, n) -> g.rests(id, "book/" + item, DONE, n + " copies"));
        return id;
    }

    /** Every expectation there is, open or over, with what it rests on; and what is still to be made of the month. */
    private void expected(Graph g, Instant now, String month, YearMonth of) {
        Map<String, String> proposed = new TreeMap<>();
        expectations.proposals().forEach(p -> proposed.merge(p.id().replaceFirst("^" + p.kind() + "-", ""), p.id(),
                (a, b) -> a + ", or " + b));
        List<String> made = new ArrayList<>();
        for (Standing s : open.all(now)) {
            if (Shops.uneventful(s, Expectations.day(now))) {
                continue;
            }
            expectation(g, s, proposed);
            Address outcome = Address.parse(s.opening().outcome());
            if (s.opening().expectation().endsWith("?id=" + of)) {
                made.add(outcome.name());
                boolean had = s.state() == Expectation.State.MET || !s.parts().isEmpty();
                g.rests(id(s), month, had ? DONE : BREAKS, null);
            }
        }
        for (String each : List.of(Popularity.TITLES, Vat.OUTCOME.name())) {
            if (!made.contains(each)) {
                g.rests("outcome/" + each, month, BREAKS, null);
            }
        }
    }

    private static String id(Standing s) {
        return "expectation/" + s.opening().expectation().replaceFirst("^pkg:expectation/", "").replace("?id=", "/");
    }

    private void expectation(Graph g, Standing s, Map<String, String> proposed) {
        ObjectNode n = g.node(id(s), "expectation", s.opening().what() + ", for "
                + Expectations.day(Expectations.day(s.opening().start())));
        n.put("open", s.open()).put("state", switch (s.state()) {
            case WAITING -> "waiting";
            case IN_DANGER -> "in danger";
            case CHASING -> "late";
            case MET -> "met";
            case BREACHED -> "not met";
            case CALLED_OFF -> "called off" + (s.parts().isEmpty() ? ", since " + s.reasons().get(0) : "");
        });
        String cycle = s.opening().expectation().replaceFirst(".*[?]id=", "");
        if (s.opening().what().startsWith("Order " + cycle + ",")) {
            n.put("short", "order " + cycle);
        }
        if (s.open() && s.opening().of() != null && proposed.containsKey(cycle)) {
            n.put("action", "the governor proposes " + proposed.get(cycle));
        }
        if (s.opening().of() != null) {
            g.rests(id(s), who(s.opening().of()), s.open() ? BREAKS : DONE, null);
        }
        for (Standing part : s.parts()) {
            expectation(g, part, proposed);
            g.rests(id(s), id(part), part.open() ? BREAKS : DONE, null);
        }
    }

    /** Each book there is, what is left of it in each shop, and the orders for it. */
    private void items(Graph g, Instant now) {
        Map<String, BookList.Book> known = new TreeMap<>();
        for (BookList.Book b : list.view(now).books()) {
            known.put(b.item(), b);
            ObjectNode n = g.node("book/" + b.item(), "book", b.title() + " (" + b.item() + ")");
            n.putArray("names").add(b.item()).add(b.title());
            if (b.withdrawn() != null) {
                n.put("note", b.supplier() + " withdrew it, by its list for " + Expectations.day(LocalDate.parse(b.withdrawn())));
            }
        }
        for (Shelves.Shelf s : shelves.view(null).shelves()) {
            String id = "shelf/" + s.shop() + "/" + s.item();
            boolean gone = Optional.ofNullable(known.get(s.item())).map(BookList.Book::withdrawn).isPresent();
            g.node(id, "shelf", capital(s.shop())).put("short", "what each shop has").put("state", s.left() + " left" + (gone ? ", and no more will be ordered"
                    : s.low() ? ", fewer than the " + s.keep() + " it wants" : ""));
            g.rests(id, "book/" + s.item(), BREAKS, null);
            g.rests("data/shelves", id, BREAKS, null);
        }
        expectations.ordered().forEach((expectation, item) -> g.rests("expectation/" + expectation.replaceFirst("^pkg:expectation/", "")
                .replace("?id=", "/"), "book/" + item, BREAKS, null));
    }
}
