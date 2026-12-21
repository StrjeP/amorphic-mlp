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
 */
final class Orders {

    static final String KIND = "order";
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
     * @param ordered  the morning it was approved
     * @param promised the day the shops were promised it for
     * @param shops    how many copies for each shop
     * @param price    what we pay for a copy
     */
    record Order(String id, String item, String title, String of, String ordered, String promised,
            Map<String, Integer> shops, int copies, String price, String cost) {}

    /** Publishes what is asked of the wholesaler, unless it is there. */
    List<String> publish() {
        return Books.publish(published, file);
    }

    private Optional<Entry> entry(Address address) {
        return published.current().entries().stream().filter(e -> e.address().equals(address)).findFirst();
    }

    /** What the governor proposes to buy, on the morning of {@code day}. */
    List<Governance.Proposal> proposals(LocalDate day) {
        return wanted(day).stream().map(w -> new Governance.Proposal("order-" + w.order().id(), KIND, subject().toString(),
                w.why(), w.evidence(), List.of(), List.of(), List.of(),
                "Waiting for any one person to approve: it spends money, and makes the shops a promise.")).toList();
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
        Map<String, BookList.Book> books = list.view(Promises.lookedAt(day)).books().stream()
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
            BigDecimal price = new BigDecimal(book.price()).multiply(BigDecimal.valueOf(100 - rules.path("percent-off").asInt()))
                    .movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
            LocalDate promised = day.plusDays(rules.path("at-least-days").asInt()).with(TemporalAdjusters.nextOrSame(
                    DayOfWeek.valueOf(rules.path("promised").asText().toUpperCase(Locale.ROOT))));
            String of = Asked.read(asked.get().aspects().get("asked").body()).of();
            long before = made().stream().filter(o -> o.item().equals(item)).count();
            Order order = new Order(item + "-" + (before + 1), item, book.title(), of, day.toString(), promised.toString(),
                    shops, copies, price.toPlainString(), price.multiply(BigDecimal.valueOf(copies)).toPlainString());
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
                    + " shops. Buying " + copies + " copies from " + of + " promises the shops enough of it by "
                    + Promises.day(promised) + ".", evidence));
        });
        return out;
    }

    /** Whether an order for {@code item} is still to come, or came too late to be on the shelves as last worked out. */
    private boolean onItsWay(String item, LocalDate asOf, LocalDate day) {
        for (Order o : made()) {
            if (!o.item().equals(item)) {
                continue;
            }
            Optional<Standing> s = open.standing(expectation(o), Promises.lookedAt(day));
            if (s.isEmpty() || s.get().open() || s.get().arrived() != null
                    && Promises.day(s.get().arrived()).isAfter(asOf)) {
                return true;
            }
        }
        return false;
    }

    /** Every order approved, oldest first: read from the decisions, which are where an order is written down. */
    List<Order> made() {
        return decisions.all().stream().filter(d -> d.how().equals(Decision.MADE) && KIND.equals(d.kind()))
                .map(d -> order(d.details().path("order"))).toList();
    }

    private static Order order(JsonNode n) {
        Map<String, Integer> shops = new TreeMap<>();
        n.path("shops").properties().forEach(e -> shops.put(e.getKey(), e.getValue().asInt()));
        return new Order(n.path("id").asText(), n.path("item").asText(), n.path("title").asText(), n.path("of").asText(),
                n.path("ordered").asText(), n.path("promised").asText(), shops, n.path("copies").asInt(),
                n.path("price").asText(), n.path("cost").asText());
    }

    /** Approves an order, as {@code by}, on the morning of {@code day}: written down first, then sent. */
    Governance.Outcome approve(String id, String by, LocalDate day) {
        Optional<Wanted> found = wanted(day).stream().filter(w -> ("order-" + w.order().id()).equals(id)).findFirst();
        if (found.isEmpty()) {
            return Governance.Outcome.refused("nothing proposed as " + id + " now; ./demo propose says what is");
        }
        Wanted w = found.get();
        JsonNode details = JsonNodeFactory.instance.objectNode().set("order", new ObjectMapper().valueToTree(w.order()));
        Decision d = approvals.made(new dev.amorphic.approval.Proposal(id, KIND, subject(), w.why(), w.evidence(),
                Approvers.anyone(), List.of(), details, false), by, null, null, List.of(), details);
        send(Promises.lookedAt(day));
        return new Governance.Outcome(List.of(Governance.own(d)), null);
    }

    static String expectation(Order o) {
        return OpenExpectations.id(OUTCOME, o.id());
    }

    /**
     * Opens what is expected of each order approved, and posts it, unless that is done: an order approved just before we
     * were stopped goes out when we start again, and under the same number.
     */
    void send(Instant now) {
        for (Order o : made()) {
            Entry shelf = entry(subject()).orElseThrow();
            Instant start = LocalDate.parse(o.promised()).atStartOfDay(Deliveries.ZONE).toInstant();
            String promise = OpenExpectations.id(shelf.address(), o.item() + "-" + o.promised());
            open.open(new Opening(promise, shelf.address().toString(), null, "Enough of " + o.title() + " in every shop",
                    start, Deliveries.ZONE.getId(), shelf.aspects().get("expectation").body(), null), now);
            open.open(new Opening(expectation(o), OUTCOME.toString(), o.of(), "Order " + o.id() + ", " + o.copies()
                    + " copies of " + o.title(), start, Deliveries.ZONE.getId(),
                    entry(OUTCOME).orElseThrow().aspects().get("expectation").body(), promise), now);
            outsiders.to(o.of(), o.ordered() + "-order-" + o.id() + ".csv", new Table(
                    List.of("order", "item", "shop", "quantity", "price", "wanted_by"),
                    o.shops().entrySet().stream().map(s -> List.of(o.id(), o.item(), s.getKey(),
                            Integer.toString(s.getValue()), o.price(), o.promised())).toList()).text());
        }
    }

    /** Takes in what the wholesaler has sent by {@code now}: what they tell us as their word, and the books by counting. */
    List<String> takeIn(Instant now) {
        Map<String, Order> orders = made().stream().collect(Collectors.toMap(Order::id, o -> o));
        List<String> out = new ArrayList<>();
        for (String of : orders.values().stream().map(Order::of).distinct().toList()) {
            for (Outsiders.Came c : outsiders.from(of)) {
                Matcher name = MESSAGE.matcher(c.name());
                if (c.at().isAfter(now) || !name.matches() || !orders.containsKey(name.group(1))) {
                    continue;
                }
                Order o = orders.get(name.group(1));
                try {
                    String said = name.group(2).equals(GOODS) ? count(o, c) : told(o, name.group(2), c);
                    if (said != null) {
                        out.add(said);
                    }
                } catch (IllegalArgumentException | IndexOutOfBoundsException | java.time.DateTimeException e) {
                    if (outsiders.to(of, Promises.day(now) + "-refused-" + c.name().replace(".csv", ".txt"),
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
        Table t = Table.parse(c.text(), c.name());
        List<String> row = t.rows().get(0);
        int copies = Integer.parseInt(row.get(t.column("quantity")));
        String says = copies + " copies, " + (step.equals(CONFIRMED)
                ? "here on " + Promises.day(LocalDate.parse(row.get(t.column("arrives"))))
                : "and an invoice for £" + row.get(t.column("invoice")));
        return open.told(expectation(o), c.at(), step, c.name(), says)
                ? o.of() + "'s word that order " + o.id() + " is " + step + ": " + says : null;
    }

    /** What the wholesaler said they sent of {@code o}, or null while they haven't. */
    private Integer said(Order o) {
        return outsiders.from(o.of()).stream().filter(c -> c.name().equals(o.id() + "-" + SENT + ".csv")).findFirst()
                .map(c -> {
                    Table t = Table.parse(c.text(), c.name());
                    return Integer.parseInt(t.rows().get(0).get(t.column("quantity")));
                }).orElse(null);
    }

    /** Counts the books themselves, one by one, whatever the wholesaler said of them. */
    private String count(Order o, Outsiders.Came c) {
        String stored = "goods/" + o.id() + ".csv";
        if (open.events().stream().anyMatch(e -> e.expectation().equals(expectation(o)) && stored.equals(e.arrived()))) {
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
        Integer said = said(o);
        int allowed = o.copies() * file.path("ordering").path("missing-percent").asInt() / 100;
        String found = copies + " counted, " + (said == null ? "of " + o.copies() + " ordered"
                : said == copies ? "as " + o.of() + " said" : "where " + o.of() + " said " + said);
        Quality facts = new Quality(List.of(
                Quality.Fact.of(stored, "counted", true, Map.of("copies", (long) copies)),
                Quality.Fact.of(stored, "near-enough", o.copies() - copies <= allowed,
                        Map.of("ordered", (long) o.copies(), "allowed_missing", (long) allowed))));
        // Kept before it is recorded, as the lists are.
        store.write(stored, new Table(List.of("order", "item", "shop", "counted"), counted.entrySet().stream()
                .map(e -> List.of(o.id(), o.item(), e.getKey(), e.getValue().toString())).toList()));
        if (log.deliveries().stream().noneMatch(d -> d.location().equals(GOODS_IN) && d.cycle().equals(o.id()))) {
            log.append(new Delivery(GOODS_IN, Delivery.LIVE, o.id(), new Dataset(Dataset.id("goods-in", o.id(), 1), null,
                    stored, Dataset.hash(store.bytes(stored))), null, null, c.at(), facts));
        }
        open.arrived(expectation(o), c.at(), stored, facts, found);
        return "order " + o.id() + " itself: " + found;
    }
}
