package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
import dev.amorphic.approval.Decision;
import dev.amorphic.approval.Decisions;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.Quality;
import dev.amorphic.expectation.Asked;
import dev.amorphic.expectation.OpenExpectations;
import dev.amorphic.expectation.OpenExpectations.Opening;
import dev.amorphic.expectation.OpenExpectations.Standing;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Books bought from the wholesaler (act 2, slice 2). When a title runs low the governor proposes an order; a person
 * approves it, since it spends money; and it is then followed for as long as it takes, across nights and restarts.
 *
 * <p>The decision that approves an order holds the whole of it, and is written down before anything is sent. Everything
 * after is done from that record, and can be done again: the order goes out under its own number, so stopping half way
 * never asks the wholesaler twice.
 *
 * <p>The wholesaler tells us it is confirmed, and that it is sent. That is their word. Only the books, counted here, meet
 * what we expect of them.
 *
 * <p>When their word is that they can't do all of it in time, the expectation is in danger days before it is late, and
 * a person chooses (slice 3): give the shops a new date, or buy the rest elsewhere for more. Either way the order is
 * split in two, and both serve the one expectation.
 *
 * <p>When a supplier withdraws a book that is on order, a person may cancel the order until it is sent (slice 6).
 */
final class Orders {

    static final String KIND = "order";
    static final String NEW_DATE = "new-date";
    static final String BUY_ELSEWHERE = "buy-elsewhere";
    static final String CANCEL = "cancel";
    /** What is added to an order's number for the part of it that comes later. */
    private static final String REST = "-rest";
    private static final Address ELSEWHERE = Address.parse("pkg:outcome/quick-order@1.0");
    static final Address OUTCOME = Address.parse("pkg:outcome/purchase-order@1.0");
    static final Address GOODS_IN = Address.parse("pkg:location/goods-in");
    static final String CONFIRMED = "confirmed";
    static final String SENT = "sent";
    private static final String GOODS = "goods";
    private static final Pattern MESSAGE = Pattern.compile("(.+)-(" + CONFIRMED + "|" + SENT + "|" + GOODS + ")\\.csv");
    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    private final FileCatalogue published;
    private final Outsiders outsiders;
    private final Shelves shelves;
    private final BookList list;
    private final Approvals approvals;
    private final Decisions decisions;
    private final OpenExpectations open;
    private final DeliveryLog log;
    private final DatasetStore store;
    private final JsonNode file;

    Orders(FileCatalogue published, Outsiders outsiders, Shelves shelves, BookList list, Approvals approvals,
            Decisions decisions, OpenExpectations open, DeliveryLog log, DatasetStore store, Path env) {
        this.published = published;
        this.outsiders = outsiders;
        this.shelves = shelves;
        this.list = list;
        this.approvals = approvals;
        this.decisions = decisions;
        this.open = open;
        this.log = log;
        this.store = store;
        try {
            this.file = YAML.readTree(Files.readString(env.resolve("wholesaler.yaml")));
        } catch (IOException e) {
            throw new UncheckedIOException("can't read wholesaler.yaml", e);
        }
    }

    /**
     * A purchase order, as approved.
     *
     * @param id       its number: the title's, and how many times we have ordered it
     * @param outcome  the outcome it is a case of, which says what is expected of whom
     * @param ordered  the morning it was approved
     * @param needed   the day it is needed by
     * @param serves   the cycle of what the shops expect, which it serves
     * @param from     the order it was split from, or null
     * @param shops    how many copies for each shop
     * @param price    what we pay for a copy
     */
    record Order(String id, String outcome, String item, String title, String of, String ordered, String needed,
            String serves, String from, Map<String, Integer> shops, int copies, String price, String cost) {

        String expectation() {
            return OpenExpectations.id(Address.parse(outcome), id);
        }

        String what() {
            return "Order " + id + ", " + copies + " copies of " + title;
        }

        Instant start() {
            return LocalDate.parse(needed).atStartOfDay(Deliveries.ZONE).toInstant();
        }

        /** The same order, for only these shops' copies. */
        Order only(Map<String, Integer> shops) {
            int copies = shops.values().stream().mapToInt(Integer::intValue).sum();
            return new Order(id, outcome, item, title, of, ordered, needed, serves, from, shops, copies, price,
                    new BigDecimal(price).multiply(BigDecimal.valueOf(copies)).toPlainString());
        }
    }

    /**
     * A choice made when an order can't all come in time: what is kept of it, and the order for the rest.
     *
     * @param why why it was split, in words
     */
    record Split(String choice, String why, Order keep, Order rest) {}

    /** A split, and who chose it. */
    private record Chosen(Split split, String by) {}

    /** Publishes what is asked of the wholesaler, unless it is there. */
    List<String> publish() {
        return Books.publish(published, file);
    }

    private Optional<Entry> entry(Address address) {
        return published.current().entries().stream().filter(e -> e.address().equals(address)).findFirst();
    }

    /** What the governor proposes to buy, on the morning of {@code day}. */
    List<Governance.Proposal> proposals(LocalDate day) {
        List<Governance.Proposal> out = new ArrayList<>(wanted(day).stream().map(w -> new Governance.Proposal(
                KIND + "-" + w.order().id(), KIND, subject().toString(), w.why(), w.evidence(), List.of(), List.of(),
                List.of(), "Waiting for any one person to approve: it spends money, and the shops will expect the books.")).toList());
        List<Choice> choices = choices(day);
        for (Choice c : choices) {
            boolean both = choices.stream().filter(o -> o.split().keep().id().equals(c.split().keep().id())).count() > 1;
            out.add(new Governance.Proposal(c.id(), c.split().choice(), subject().toString(), c.split().why(), c.evidence(),
                    List.of(), List.of(), List.of(), (both ? "One of two ways out: approving either closes the other. "
                            : entry(ELSEWHERE).isEmpty() ? "" : "It is too late to buy the rest elsewhere. ")
                            + "Any one person may approve. Left alone, the expectation won't be met."));
        }
        for (Unwanted u : unwanted(day)) {
            out.add(new Governance.Proposal(CANCEL + "-" + u.order().id(), CANCEL, subject().toString(), u.why(), u.evidence(),
                    List.of(), List.of(), List.of(), "Any one person may approve, until " + u.order().of()
                            + " says it is sent. Left alone, the books will come."));
        }
        return out;
    }

    /** An order for a book withdrawn since, that can still be cancelled. */
    private record Unwanted(Order order, String why, List<String> evidence) {}

    private List<Unwanted> unwanted(LocalDate day) {
        List<Unwanted> out = new ArrayList<>();
        if (day == null || made().isEmpty()) {
            return out;
        }
        Instant now = Expectations.lookedAt(day);
        Map<String, BookList.Book> books = list.view(now).books().stream().collect(Collectors.toMap(BookList.Book::item, b -> b));
        for (Order o : made()) {
            BookList.Book book = books.get(o.item());
            Optional<Standing> s = open.standing(o.expectation(), now);
            if (book == null || book.withdrawn() == null || s.isEmpty() || !s.get().open()
                    || s.get().steps().stream().anyMatch(x -> x.name().equals(SENT) && x.told() != null)) {
                continue;
            }
            Shelves.View view = shelves.view(null);
            out.add(new Unwanted(o, book.supplier() + " has withdrawn " + o.title() + " (" + o.item() + ") since it was ordered. "
                    + "We wouldn't order it now. Cancelling order " + o.id() + " saves £" + o.cost()
                    + ", and calls off what the shops expect of it.", List.of(
                            "withdrawn by " + book.supplier() + "'s list of " + Expectations.day(LocalDate.parse(book.withdrawn()))
                                    + "; ordered on " + Expectations.day(LocalDate.parse(o.ordered())),
                            o.copies() + " copies still to come from " + o.of() + ", not sent yet by anything it has told us",
                            "on the shelves after the night of " + view.asOf() + ": " + view.shelves().stream()
                                    .filter(x -> x.item().equals(o.item())).map(x -> x.shop() + " " + x.left())
                                    .collect(Collectors.joining(", ")))));
        }
        return out;
    }

    /** An order cancelled: when, why, and by whom. */
    private record Cancelled(Order order, LocalDate day, String why, String by) {}

    private List<Cancelled> cancelled() {
        Map<String, Order> orders = made().stream().collect(Collectors.toMap(Order::id, o -> o));
        return decided(CANCEL).map(d -> new Cancelled(orders.get(d.details().path(CANCEL).path("order").asText()),
                LocalDate.parse(d.details().path(CANCEL).path("day").asText()), d.details().path(CANCEL).path("why").asText(),
                d.by())).toList();
    }

    /** Whether {@code id} is a proposal of ours. */
    static boolean owns(String id) {
        return id.startsWith(KIND + "-") || id.startsWith(NEW_DATE + "-") || id.startsWith(BUY_ELSEWHERE + "-")
                || id.startsWith(CANCEL + "-");
    }

    private record Choice(Split split, List<String> evidence) {

        String id() {
            return split.choice() + "-" + split.keep().id();
        }
    }

    /** The ways out of each order in danger: until the first of its books come, while there is still time for them. */
    private List<Choice> choices(LocalDate day) {
        List<Choice> out = new ArrayList<>();
        if (day == null) {
            return out;
        }
        Instant now = Expectations.lookedAt(day);
        for (Order o : approved()) {
            Optional<Standing> s = open.standing(o.expectation(), now);
            if (s.isEmpty() || !s.get().open() || s.get().danger() == null || open.events().stream()
                    .anyMatch(e -> e.expectation().equals(o.expectation()) && e.happened().equals(OpenExpectations.ARRIVED))) {
                continue;
            }
            Confirmed c = confirmed(o).orElseThrow();
            LocalDate needed = LocalDate.parse(o.needed());
            if (c.inTime() == 0 || c.later() == null) {
                continue; // nothing to split
            }
            // They fill an order line by line, so the first shops on it have theirs first.
            Map<String, Integer> first = new TreeMap<>();
            Map<String, Integer> later = new TreeMap<>();
            int left = c.inTime();
            for (Map.Entry<String, Integer> shop : o.shops().entrySet()) {
                int now1 = Math.min(left, shop.getValue());
                left -= now1;
                if (now1 > 0) {
                    first.put(shop.getKey(), now1);
                }
                if (shop.getValue() > now1) {
                    later.put(shop.getKey(), shop.getValue() - now1);
                }
            }
            Order keep = o.only(first);
            Order rest = o.only(later);
            Shelves.View view = shelves.view(null);
            String waiting = "without the rest, " + view.shelves().stream().filter(x -> x.item().equals(o.item())
                    && later.containsKey(x.shop())).map(x -> x.shop() + " has " + x.left()).collect(Collectors.joining(", "))
                    + " after the night of " + view.asOf();
            String danger = capital(s.get().danger()) + ".";
            if (day.isBefore(needed)) {
                Order second = new Order(o.id() + REST, o.outcome(), o.item(), o.title(), o.of(), day.toString(),
                        c.later().toString(), o.serves(), o.id(), later, rest.copies(), o.price(), rest.cost());
                out.add(new Choice(new Split(NEW_DATE, danger + " This gives the shops a new date, "
                        + Expectations.day(c.later()) + " in place of " + Expectations.day(needed) + ", and costs no more.",
                        keep, second), List.of(waiting, "the " + o.copies() + " copies still cost £" + o.cost())));
            }
            JsonNode rules = file.path("ordering").path("elsewhere");
            // A run started before there was anywhere else to buy has nobody to ask.
            if (entry(ELSEWHERE).isPresent() && !day.plusDays(rules.path("at-least-days").asInt()).isAfter(needed)) {
                String of = Asked.read(entry(ELSEWHERE).get().aspects().get("asked").body()).of();
                BigDecimal price = price(o.item(), day, rules);
                BigDecimal cost = price.multiply(BigDecimal.valueOf(rest.copies()));
                Order second = new Order(o.item() + "-" + next(o.item()), ELSEWHERE.toString(), o.item(), o.title(), of,
                        day.toString(), o.needed(), o.serves(), o.id(), later, rest.copies(), price.toPlainString(),
                        cost.toPlainString());
                out.add(new Choice(new Split(BUY_ELSEWHERE, danger + " This keeps " + Expectations.day(needed)
                        + ", by buying the other " + rest.copies() + " from " + of + " for more.", keep, second),
                        List.of(waiting, rest.copies() + " copies at £" + price + ": £" + cost.toPlainString() + ", £"
                                + cost.subtract(new BigDecimal(rest.cost())).toPlainString() + " more than " + o.of()
                                + " would charge")));
            }
        }
        return out;
    }

    private static String capital(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /** What we pay for a copy: the price on the cover, less what they take off. */
    private BigDecimal price(String item, LocalDate day, JsonNode rules) {
        BookList.Book book = list.view(Expectations.lookedAt(day)).books().stream().filter(b -> b.item().equals(item))
                .findFirst().orElseThrow();
        return new BigDecimal(book.price()).multiply(BigDecimal.valueOf(100 - rules.path("percent-off").asInt()))
                .movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
    }

    /** The number of the next order for {@code item}. */
    private int next(String item) {
        Pattern number = Pattern.compile(Pattern.quote(item) + "-(\\d+)");
        return 1 + made().stream().map(o -> number.matcher(o.id())).filter(Matcher::matches)
                .mapToInt(m -> Integer.parseInt(m.group(1))).max().orElse(0);
    }

    /** What the wholesaler said of an order when it confirmed it: how many by the day it is needed, and the rest when. */
    private record Confirmed(String says, int inTime, LocalDate later) {}

    private Optional<Confirmed> confirmed(Order o) {
        return outsiders.from(o.of()).stream().filter(c -> c.name().equals(o.id() + "-" + CONFIRMED + ".csv")).findFirst()
                .map(c -> confirmed(o, c));
    }

    private static Confirmed confirmed(Order o, Outsiders.Came c) {
        Table t = Table.parse(c.text(), c.name());
        List<String> says = new ArrayList<>();
        int inTime = 0;
        LocalDate later = null;
        for (List<String> row : t.rows()) {
            int copies = Integer.parseInt(row.get(t.column("quantity")));
            LocalDate arrives = LocalDate.parse(row.get(t.column("arrives")));
            says.add(copies + (says.isEmpty() ? " copies, here" : "") + " on " + Expectations.day(arrives));
            if (arrives.isAfter(LocalDate.parse(o.needed()))) {
                later = later == null || arrives.isAfter(later) ? arrives : later;
            } else {
                inTime += copies;
            }
        }
        if (says.isEmpty()) {
            throw new IllegalArgumentException("it says nothing");
        }
        return new Confirmed(String.join(", and ", says), inTime, later);
    }

    private static Address subject() {
        return Address.parse("pkg:outcome/shelves-stocked@1.0");
    }

    private record Wanted(Order order, String why, List<String> evidence) {}

    private List<Wanted> wanted(LocalDate day) {
        Optional<Entry> asked = entry(OUTCOME);
        if (day == null || asked.isEmpty()) {
            return List.of();
        }
        Shelves.View view = shelves.view(null);
        if (view.asOf() == null) {
            return List.of();
        }
        JsonNode rules = file.path("ordering");
        Map<String, BookList.Book> books = list.view(Expectations.lookedAt(day)).books().stream()
                .collect(Collectors.toMap(BookList.Book::item, b -> b));
        Map<String, List<Shelves.Shelf>> low = view.low().stream()
                .collect(Collectors.groupingBy(Shelves.Shelf::item, TreeMap::new, Collectors.toList()));
        List<Wanted> out = new ArrayList<>();
        low.forEach((item, shelvesLow) -> {
            BookList.Book book = books.get(item);
            if (shelvesLow.size() < rules.path("low-in").asInt() || book == null || book.withdrawn() != null
                    || onItsWay(item, LocalDate.parse(view.asOf()), day)) {
                return;
            }
            Map<String, Integer> shops = new TreeMap<>();
            view.shelves().stream().filter(s -> s.item().equals(item))
                    .forEach(s -> shops.put(s.shop(), rules.path("each").asInt()));
            int copies = shops.values().stream().mapToInt(Integer::intValue).sum();
            BigDecimal price = price(item, day, rules);
            LocalDate needed = day.plusDays(rules.path("at-least-days").asInt()).with(TemporalAdjusters.nextOrSame(
                    DayOfWeek.valueOf(rules.path("needed").asText().toUpperCase(Locale.ROOT))));
            String of = Asked.read(asked.get().aspects().get("asked").body()).of();
            Order order = new Order(item + "-" + next(item), OUTCOME.toString(), item, book.title(), of, day.toString(),
                    needed.toString(), item + "-" + needed, null, shops, copies, price.toPlainString(),
                    price.multiply(BigDecimal.valueOf(copies)).toPlainString());
            List<String> evidence = new ArrayList<>();
            evidence.add("after the night of " + view.asOf() + ", left: " + shelvesLow.stream()
                    .map(s -> s.shop() + " " + s.left()).collect(Collectors.joining(", ")) + "; each wants at least "
                    + shelvesLow.get(0).keep());
            evidence.add(copies + " copies, " + rules.path("each").asInt() + " for each of " + shops.size() + " shops, at £"
                    + order.price() + ": £" + order.cost());
            if (!view.missing().isEmpty()) {
                evidence.add("not known: what sold on " + String.join(", ", view.missing()));
            }
            out.add(new Wanted(order, book.title() + " (" + item + ") is running low in " + shelvesLow.size()
                    + " shops. Buying " + copies + " copies from " + of + " puts enough of it in the shops by "
                    + Expectations.day(needed) + ".", evidence));
        });
        return out;
    }

    /** Whether an order for {@code item} is still to come, or came too late to be on the shelves as last worked out. */
    private boolean onItsWay(String item, LocalDate asOf, LocalDate day) {
        for (Order o : made()) {
            if (!o.item().equals(item)) {
                continue;
            }
            Optional<Standing> s = open.standing(o.expectation(), Expectations.lookedAt(day));
            if (s.isEmpty() || s.get().open() || s.get().arrived() != null
                    && Expectations.day(s.get().arrived()).isAfter(asOf)) {
                return true;
            }
        }
        return false;
    }

    /** Every order as it was approved, oldest first: read from the decisions, which are where an order is written down. */
    private List<Order> approved() {
        return decided("order").map(d -> order(d.details().path("order"))).toList();
    }

    private List<Chosen> chosen() {
        return decided("split").map(d -> {
            JsonNode n = d.details().path("split");
            return new Chosen(new Split(n.path("choice").asText(), n.path("why").asText(), order(n.path("keep")),
                    order(n.path("rest"))), d.by());
        }).toList();
    }

    private java.util.stream.Stream<Decision> decided(String holds) {
        return decisions.all().stream().filter(d -> d.how().equals(Decision.MADE) && d.details() != null
                && d.details().has(holds));
    }

    /** Every order there is, as split since it was approved. */
    List<Order> made() {
        Map<String, Order> out = new java.util.LinkedHashMap<>();
        approved().forEach(o -> out.put(o.id(), o));
        chosen().forEach(c -> {
            out.put(c.split().keep().id(), c.split().keep());
            out.put(c.split().rest().id(), c.split().rest());
        });
        return List.copyOf(out.values());
    }

    static Order order(JsonNode n) {
        Map<String, Integer> shops = new TreeMap<>();
        n.path("shops").properties().forEach(e -> shops.put(e.getKey(), e.getValue().asInt()));
        String item = n.path("item").asText();
        String needed = n.path("needed").asText(n.path("promised").asText());
        // An order written before there were two wholesalers says neither which it is nor what it serves, and one written
        // on or before 21 December 2026 may have other names for the day and for that.
        return new Order(n.path("id").asText(), n.path("outcome").asText(OUTCOME.toString()), item, n.path("title").asText(),
                n.path("of").asText(), n.path("ordered").asText(), needed,
                n.path("serves").asText(n.path("promise").asText(item + "-" + needed)),
                n.path("from").asText(null), shops, n.path("copies").asInt(), n.path("price").asText(), n.path("cost").asText());
    }

    /** Approves a proposal of ours, as {@code by}, on the morning of {@code day}: written down first, then acted on. */
    Governance.Outcome approve(String id, String by, LocalDate day) {
        ObjectMapper json = new ObjectMapper();
        for (Wanted w : wanted(day)) {
            if ((KIND + "-" + w.order().id()).equals(id)) {
                return made(id, KIND, w.why(), w.evidence(), by, day,
                        JsonNodeFactory.instance.objectNode().set("order", json.valueToTree(w.order())));
            }
        }
        for (Choice c : choices(day)) {
            if (c.id().equals(id)) {
                return made(id, c.split().choice(), c.split().why(), c.evidence(), by, day,
                        JsonNodeFactory.instance.objectNode().set("split", json.valueToTree(c.split())));
            }
        }
        for (Unwanted u : unwanted(day)) {
            if ((CANCEL + "-" + u.order().id()).equals(id)) {
                return made(id, CANCEL, u.why(), u.evidence(), by, day, JsonNodeFactory.instance.objectNode().set(CANCEL,
                        JsonNodeFactory.instance.objectNode().put("order", u.order().id()).put("day", day.toString())
                                .put("why", list.view(Expectations.lookedAt(day)).books().stream()
                                        .filter(b -> b.item().equals(u.order().item())).findFirst().orElseThrow().supplier()
                                        + " withdrew it")));
            }
        }
        return Governance.Outcome.refused("nothing proposed as " + id + " now; ./demo propose says what is");
    }

    private Governance.Outcome made(String id, String kind, String why, List<String> evidence, String by, LocalDate day,
            JsonNode details) {
        Decision d = approvals.made(new dev.amorphic.approval.Proposal(id, kind, subject(), why, evidence,
                Approvers.anyone(), List.of(), details, false), by, null, null, List.of(), details);
        send(Expectations.lookedAt(day));
        return new Governance.Outcome(List.of(Governance.own(d)), null);
    }

    /**
     * Does what follows from each decision, unless that is done: opens what is expected of an order and posts it, and
     * splits one that was split. An order approved just before we were stopped goes out when we start again, and under the
     * same number.
     */
    void send(Instant now) {
        for (Order o : approved()) {
            Entry shelf = entry(subject()).orElseThrow();
            open.open(new Opening(expectation(o), shelf.address().toString(), null, "Enough of " + o.title() + " in every shop",
                    o.start(), Deliveries.ZONE.getId(), shelf.aspects().get("expectation").body(), null), now);
            open(o, now);
            post(o);
        }
        for (Chosen c : chosen()) {
            Order keep = c.split().keep();
            Order rest = c.split().rest();
            revise(keep.expectation(), keep.what(), keep.start(), c, now);
            open(rest, now);
            if (c.split().choice().equals(NEW_DATE)) {
                revise(expectation(keep), null, rest.start(), c, now);
                outsiders.to(keep.of(), rest.ordered() + "-yes-" + rest.id() + ".txt", "Order " + keep.id() + ": please send the "
                        + keep.copies() + " as you said, and the other " + rest.copies() + " for " + Expectations.day(LocalDate
                                .parse(rest.needed())) + ".\n");
                // They have confirmed it already, when they confirmed the whole.
                open.told(rest.expectation(), now, CONFIRMED, keep.id() + "-" + CONFIRMED + ".csv", rest.copies()
                        + " copies, here on " + Expectations.day(LocalDate.parse(rest.needed())));
            } else {
                outsiders.to(keep.of(), rest.ordered() + "-only-" + keep.id() + ".txt", "Order " + keep.id()
                        + ": please send only the " + keep.copies() + ". We don't need the other " + rest.copies() + ".\n");
                post(rest);
            }
        }
        for (Cancelled c : cancelled()) {
            outsiders.to(c.order().of(), c.day() + "-" + CANCEL + "-" + c.order().id() + ".txt", "Order " + c.order().id()
                    + ": please cancel it, and send no more of it.\n");
            if (made().stream().noneMatch(o -> o.id().equals(c.order().id() + REST))) {
                // Theirs to send later, unless it was made an order of its own.
                outsiders.to(c.order().of(), c.day() + "-" + CANCEL + "-" + c.order().id() + REST + ".txt", "Order "
                        + c.order().id() + ": and nothing later of it, please.\n");
            }
            open.callOff(c.order().expectation(), Expectations.lookedAt(c.day()), c.why(), c.by());
        }
    }

    private static String expectation(Order o) {
        return OpenExpectations.id(subject(), o.serves());
    }

    private void open(Order o, Instant now) {
        open.open(new Opening(o.expectation(), o.outcome(), o.of(), o.what(), o.start(), Deliveries.ZONE.getId(),
                entry(Address.parse(o.outcome())).orElseThrow().aspects().get("expectation").body(), expectation(o),
                o.from() == null ? null : OpenExpectations.id(OUTCOME, o.from())), now);
    }

    /** @param what what it is from now on, or null for what it was */
    private void revise(String expectation, String what, Instant start, Chosen c, Instant now) {
        Opening is = open.standing(expectation, now).orElseThrow().opening();
        open.revise(is.changed(what == null ? is.what() : what, start), now, c.split().why(), c.by());
    }

    private void post(Order o) {
        outsiders.to(o.of(), o.ordered() + "-order-" + o.id() + ".csv", new Table(
                List.of("order", "item", "shop", "quantity", "price", "wanted_by"),
                o.shops().entrySet().stream().map(s -> List.of(o.id(), o.item(), s.getKey(),
                        Integer.toString(s.getValue()), o.price(), o.needed())).toList()).text());
    }

    /** Takes in what the wholesaler has sent by {@code now}: what they tell us as their word, and the books by counting. */
    List<String> takeIn(Instant now) {
        Map<String, Order> orders = made().stream().collect(Collectors.toMap(Order::id, o -> o));
        List<String> out = new ArrayList<>();
        for (String of : orders.values().stream().map(Order::of).distinct().toList()) {
            for (Outsiders.Came c : outsiders.from(of)) {
                Matcher name = MESSAGE.matcher(c.name());
                if (c.at().isAfter(now) || !name.matches()) {
                    continue;
                }
                String box = name.group(1);
                // The rest of an order nobody split still comes, and is that order's.
                Order o = orders.getOrDefault(box, orders.get(box.replaceFirst(REST + "$", "")));
                if (o == null || !o.of().equals(of) || !o.id().equals(box) && !name.group(2).equals(GOODS)) {
                    continue;
                }
                try {
                    String said = name.group(2).equals(GOODS) ? count(o, box, c) : told(o, name.group(2), c);
                    if (said != null) {
                        out.add(said);
                    }
                } catch (IllegalArgumentException | IndexOutOfBoundsException | java.time.DateTimeException e) {
                    if (outsiders.to(of, Expectations.day(now) + "-refused-" + c.name().replace(".csv", ".txt"),
                            "We can't read what you sent about order " + o.id() + ": " + e.getMessage()
                                    + ". Please send it again.\n")) {
                        out.add("something about order " + o.id() + " that can't be read: " + e.getMessage());
                    }
                }
            }
        }
        return out;
    }

    private String told(Order o, String step, Outsiders.Came c) {
        String says;
        String doubt;
        if (step.equals(CONFIRMED)) {
            Confirmed confirmed = confirmed(o, c);
            says = confirmed.says();
            doubt = doubt(o, confirmed);
        } else {
            Table t = Table.parse(c.text(), c.name());
            List<String> row = t.rows().get(0);
            int copies = Integer.parseInt(row.get(t.column("quantity")));
            says = copies + " copies, and an invoice for £" + row.get(t.column("invoice"));
            // Sending part of it settles nothing about the rest: what put it in danger still does.
            doubt = o.copies() - copies <= allowed(o) ? null : confirmed(o).map(w -> doubt(o, w))
                    .orElse(o.of() + " has sent " + copies + " of the " + o.copies());
        }
        return open.told(o.expectation(), c.at(), step, c.name(), says, doubt)
                ? o.of() + "'s word that order " + o.id() + " is " + step + ": " + says : null;
    }

    /** Why, by what they confirmed, {@code o} can't be here in time; null if it can. */
    private String doubt(Order o, Confirmed c) {
        if (o.copies() - c.inTime() <= allowed(o)) {
            return null;
        }
        return o.of() + " can send " + c.inTime() + " of the " + o.copies() + " by "
                + Expectations.day(LocalDate.parse(o.needed())) + (c.later() == null ? "" : ", and the other "
                        + (o.copies() - c.inTime()) + " on " + Expectations.day(c.later()));
    }

    /** How many copies may be missing from {@code o} for it still to be near enough. */
    private int allowed(Order o) {
        return o.copies() * file.path("ordering").path("missing-percent").asInt() / 100;
    }

    /**
     * What came of an order for one shop.
     *
     * @param invoiced how many of its copies we were charged for, by the wholesaler's word
     * @param counted  how many we counted in
     */
    record Received(LocalDate on, String order, String item, String shop, String price, int invoiced, int counted) {}

    /** Every box counted in, by shop, oldest first. An invoice is for a whole box, filled as the order is, line by line. */
    List<Received> received() {
        Map<String, Order> orders = made().stream().collect(Collectors.toMap(Order::id, o -> o));
        Map<String, Map<String, Integer>> toCome = new TreeMap<>();
        List<Received> out = new ArrayList<>();
        for (Delivery d : log.deliveries()) {
            if (!d.location().equals(GOODS_IN)) {
                continue;
            }
            Table t = store.read(d.dataset().stored()).table();
            Order o = orders.get(t.rows().get(0).get(t.column("order")));
            Map<String, Integer> due = toCome.computeIfAbsent(o.id(), k -> new TreeMap<>(o.shops()));
            Integer said = said(o, d.cycle());
            int left = said == null ? 0 : said;
            for (List<String> r : t.rows()) {
                String shop = r.get(t.column("shop"));
                int counted = Integer.parseInt(r.get(t.column("counted")));
                int invoiced = said == null ? counted : Math.min(left, due.getOrDefault(shop, 0));
                left -= invoiced;
                due.merge(shop, -invoiced, Integer::sum);
                if (invoiced > 0 || counted > 0) {
                    out.add(new Received(Expectations.day(d.at()), o.id(), o.item(), shop, o.price(), invoiced, counted));
                }
            }
        }
        return out;
    }

    /** What the wholesaler said they sent in {@code box}, or null while they haven't. */
    private Integer said(Order o, String box) {
        return outsiders.from(o.of()).stream().filter(c -> c.name().equals(box + "-" + SENT + ".csv")).findFirst()
                .map(c -> {
                    Table t = Table.parse(c.text(), c.name());
                    return Integer.parseInt(t.rows().get(0).get(t.column("quantity")));
                }).orElse(null);
    }

    /** Counts the books themselves, one by one, whatever the wholesaler said of them. */
    private String count(Order o, String box, Outsiders.Came c) {
        String stored = "goods/" + box + ".csv";
        if (open.events().stream().anyMatch(e -> e.expectation().equals(o.expectation()) && stored.equals(e.arrived()))) {
            return null;
        }
        Table goods = Table.parse(c.text(), c.name());
        Map<String, Integer> counted = new TreeMap<>();
        o.shops().keySet().forEach(s -> counted.put(s, 0));
        Set<String> seen = new HashSet<>();
        for (List<String> copy : goods.rows()) {
            String shop = copy.get(goods.column("shop"));
            if (copy.get(goods.column("item")).equals(o.item()) && counted.containsKey(shop)
                    && seen.add(copy.get(goods.column("copy")))) {
                counted.merge(shop, 1, Integer::sum);
            }
        }
        int copies = seen.size();
        Integer said = said(o, box);
        // With what came of it before, where it has come in more than one box.
        int all = copies + log.deliveries().stream().filter(d -> d.location().equals(GOODS_IN) && !box.equals(o.id())
                && d.cycle().equals(o.id())).mapToInt(d -> store.read(d.dataset().stored()).table().rows().stream()
                        .mapToInt(r -> Integer.parseInt(r.get(3))).sum()).sum();
        String found = copies + " counted, " + (said == null ? "of " + o.copies() + " ordered"
                : said == copies ? "as " + o.of() + " said" : "where " + o.of() + " said " + said);
        Quality facts = new Quality(List.of(
                Quality.Fact.of(stored, "counted", true, Map.of("copies", (long) copies)),
                Quality.Fact.of(stored, "near-enough", o.copies() - all <= allowed(o),
                        Map.of("ordered", (long) o.copies(), "allowed_missing", (long) allowed(o)))));
        // Kept before it is recorded, as the lists are.
        store.write(stored, new Table(List.of("order", "item", "shop", "counted"), counted.entrySet().stream()
                .map(e -> List.of(o.id(), o.item(), e.getKey(), e.getValue().toString())).toList()));
        if (log.deliveries().stream().noneMatch(d -> d.location().equals(GOODS_IN) && d.cycle().equals(box))) {
            log.append(new Delivery(GOODS_IN, Delivery.LIVE, box, new Dataset(Dataset.id("goods-in", box, 1), null,
                    stored, Dataset.hash(store.bytes(stored))), null, null, c.at(), facts));
        }
        open.arrived(o.expectation(), c.at(), stored, facts, found);
        return "order " + box + " itself: " + found;
    }
}
