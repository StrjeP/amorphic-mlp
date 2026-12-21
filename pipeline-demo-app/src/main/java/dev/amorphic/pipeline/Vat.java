package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A month's VAT figures (act 2, slice 4). The month's sales and purchases go out to an accountant, and what comes back is
 * something we couldn't have worked out: what carries VAT, and what each shop paid elsewhere.
 *
 * <p>So we never work the VAT out, not even to compare. What we can check is what it was worked from, against what we
 * sent, and that its own sums add up. What doesn't pass goes back with the line that is wrong. What does is published
 * with two names on it: ours for the totals, the accountant's for the VAT.
 *
 * <p>What was sent is kept as it was sent, and is what the answer is held to, whatever we count later. Nothing here sends
 * a return to anyone, or pays anything.
 */
public final class Vat {

    static final Address PROMISE = Address.parse("pkg:outcome/vat-figures@1.0");
    static final Address WORK = Address.parse("pkg:outcome/vat-worked-out@1.0");
    static final Address SENT = Address.parse("pkg:location/to-the-accountant");
    static final Address FIGURES = Address.parse("pkg:location/vat-figures");
    private static final String SALES = "sales";
    private static final String PURCHASES = "purchases";
    private static final String TAKEN = "taken";
    private static final String OURS = "stock";
    private static final List<String> COLUMNS = List.of("shop", "sales", "purchases", "vat_on_sales", "vat_on_costs", "to_pay");
    private static final Pattern MESSAGE = Pattern.compile("(vat|" + TAKEN + ")-(\\d{4}-\\d{2})(-\\d+)?\\.csv");
    private static final Pattern MONEY = Pattern.compile("-?\\d+\\.\\d{2}");

    private final FileCatalogue published;
    private final Outsiders outsiders;
    private final Orders orders;
    private final BookList list;
    private final OpenExpectations open;
    private final DeliveryLog log;
    private final DatasetStore store;
    private final JsonNode file;

    Vat(FileCatalogue published, Outsiders outsiders, Orders orders, BookList list, OpenExpectations open, DeliveryLog log,
            DatasetStore store, Path env) {
        this.published = published;
        this.outsiders = outsiders;
        this.orders = orders;
        this.list = list;
        this.open = open;
        this.log = log;
        this.store = store;
        try {
            this.file = new ObjectMapper(new YAMLFactory()).readTree(Files.readString(env.resolve("accountant.yaml")));
        } catch (IOException e) {
            throw new UncheckedIOException("can't read accountant.yaml", e);
        }
    }

    /**
     * One shop's month.
     *
     * @param sales     what it took, less what it gave back: ours
     * @param purchases what the books we counted in cost: ours
     * @param onSales   the VAT in its sales: the accountant's word, as are the next two; null until they are published
     * @param onCosts   the VAT it paid on what it bought, from us or not
     * @param toPay     the one less the other: below nothing when the shop is owed it
     */
    public record Line(String shop, String sales, String purchases, String onSales, String onCosts, String toPay) {}

    /**
     * @param month    the month, such as 2027-02, or null before there is one
     * @param promised the day the figures are promised by
     * @param due      the day each shop's return is due
     * @param state    where the promise stands
     * @param missing  the month's nights with no sales added up: nothing is sent until there are none
     * @param sent     the day the totals went out, or null
     * @param taken    what the accountant said when they had them, or null
     * @param sentBack why each answer that was sent back was
     * @param published the inventory id of the published figures, or null
     */
    public record View(String month, String promised, String due, String state, List<String> missing, String sent,
            String taken, List<String> sentBack, String published, String totalsBy, String vatBy, List<Line> lines) {}

    /** Publishes what is asked of the accountant, unless it is there. */
    List<String> publish() {
        return Books.publish(published, file);
    }

    private Optional<Entry> entry(Address address) {
        return published.current().entries().stream().filter(e -> e.address().equals(address)).findFirst();
    }

    private String accountant() {
        return Asked.read(entry(WORK).orElseThrow().aspects().get("asked").body()).of();
    }

    /** A return is due one calendar month and seven days after the month ends. */
    private static LocalDate due(YearMonth month) {
        return month.plusMonths(2).atDay(7);
    }

    private Instant start(YearMonth month) {
        return due(month).minusDays(file.path("promised").path("days-before-due").asInt())
                .atStartOfDay(Deliveries.ZONE).toInstant();
    }

    static String name(YearMonth month) {
        return month.getMonth().getDisplayName(TextStyle.FULL, Locale.UK);
    }

    /**
     * Once a month is over, promises its figures and sends its totals out: kept first, then asked for, then posted, so
     * stopping anywhere on the way sends them once. Returns what can't be done, to be noticed.
     */
    List<String> send(LocalDate day) {
        YearMonth month = YearMonth.from(day).minusMonths(1);
        Map<LocalDate, Delivery> nights = nights(month);
        if (entry(WORK).isEmpty() || nights.isEmpty()) {
            return List.of();
        }
        Instant now = Promises.lookedAt(day);
        Entry ours = entry(PROMISE).orElseThrow();
        String promise = OpenExpectations.id(PROMISE, month.toString());
        open.open(new Opening(promise, PROMISE.toString(), null, name(month) + "'s VAT figures", start(month),
                Deliveries.ZONE.getId(), ours.aspects().get("expectation").body(), null), now);
        if (sent(month, PURCHASES).isEmpty()) {
            List<String> missing = missing(month, nights);
            if (!missing.isEmpty()) {
                return day.getDayOfMonth() > 1 ? List.of() : List.of(name(month) + "'s totals can't go to the accountant: "
                        + "the sales aren't added up for " + String.join(", ", missing));
            }
            keep(month, SALES, sales(nights, now), now);
            keep(month, PURCHASES, purchases(month, now), now);
        }
        Entry work = entry(WORK).orElseThrow();
        open.open(new Opening(work(month), WORK.toString(), accountant(), work.aspects().get("about").body()
                .path("description").asText(), start(month), Deliveries.ZONE.getId(),
                work.aspects().get("expectation").body(), promise), now);
        // The sales last: the accountant starts once they have both.
        for (String what : List.of(PURCHASES, SALES)) {
            Delivery d = sent(month, what).orElseThrow();
            outsiders.to(accountant(), Promises.day(d.at()) + "-" + what + "-" + month + ".csv",
                    store.read(d.dataset().stored()).table().text());
        }
        return List.of();
    }

    private static String work(YearMonth month) {
        return OpenExpectations.id(WORK, month.toString());
    }

    private void keep(YearMonth month, String what, Table table, Instant now) {
        if (sent(month, what).isEmpty()) {
            String stored = stored(month, what);
            store.write(stored, table);
            log.append(new Delivery(SENT, Delivery.LIVE, month.toString(), new Dataset(Dataset.id("vat-" + what,
                    month.toString(), 1), null, stored, Dataset.hash(store.bytes(stored))), null, null, now, Quality.NONE));
        }
    }

    private static String stored(YearMonth month, String what) {
        return "vat/" + month + "/sent/" + what + ".csv";
    }

    /** What we sent, as it was then. */
    private Optional<Delivery> sent(YearMonth month, String what) {
        return log.deliveries().stream().filter(d -> d.location().equals(SENT)
                && d.dataset().stored().equals(stored(month, what))).findFirst();
    }

    /** Each night's latest delivered sales by book in {@code month}. */
    private Map<LocalDate, Delivery> nights(YearMonth month) {
        Map<LocalDate, Delivery> out = new TreeMap<>();
        log.deliveries().stream().filter(d -> d.location().equals(Books.LOCATION) && d.environment().equals(Delivery.LIVE)
                && d.cycle().startsWith(month.toString())).forEach(d -> out.put(LocalDate.parse(d.cycle()), d));
        return out;
    }

    private static List<String> missing(YearMonth month, Map<LocalDate, Delivery> nights) {
        return month.atDay(1).datesUntil(month.plusMonths(1).atDay(1)).filter(d -> !nights.containsKey(d))
                .map(LocalDate::toString).toList();
    }

    private Map<String, String> kinds(Instant now) {
        return list.view(now).books().stream().collect(Collectors.toMap(BookList.Book::item, BookList.Book::kind));
    }

    private static String kind(Map<String, String> kinds, String item) {
        String kind = kinds.get(item);
        if (kind == null) {
            throw new IllegalStateException("nobody has told us what " + item + " is, so the accountant couldn't tell either");
        }
        return kind;
    }

    /** What each shop took in the month for each kind of thing, less what it gave back. */
    private Table sales(Map<LocalDate, Delivery> nights, Instant now) {
        Map<String, String> kinds = kinds(now);
        Map<String, Map<String, BigDecimal>> taken = new TreeMap<>();
        for (Delivery d : nights.values()) {
            Table t = store.read(d.dataset().stored()).table();
            for (List<String> r : t.rows()) {
                taken.computeIfAbsent(r.get(t.column("shop")), k -> new TreeMap<>()).merge(
                        kind(kinds, r.get(t.column("item"))), new BigDecimal(r.get(t.column("taken"))), BigDecimal::add);
            }
        }
        List<List<String>> rows = new ArrayList<>();
        taken.forEach((shop, by) -> by.forEach((kind, amount) -> rows.add(List.of(shop, kind, amount.toPlainString()))));
        return Table.of(List.of("shop", "kind", "taken"), rows);
    }

    /** What we counted in for each shop in the month, beside what was invoiced, and what the counted ones cost. */
    private Table purchases(YearMonth month, Instant now) {
        Map<String, String> kinds = kinds(now);
        List<List<String>> rows = new ArrayList<>();
        for (Orders.Received r : orders.received()) {
            if (YearMonth.from(r.on()).equals(month)) {
                rows.add(List.of(r.shop(), r.order(), r.item(), kind(kinds, r.item()), r.price(),
                        Integer.toString(r.invoiced()), Integer.toString(r.counted()),
                        new BigDecimal(r.price()).multiply(BigDecimal.valueOf(r.counted())).toPlainString()));
            }
        }
        return Table.of(List.of("shop", "order", "item", "kind", "price", "invoiced", "counted", "cost"), rows);
    }

    /** Our totals for each shop, from what we sent: sales, then purchases. */
    private Map<String, BigDecimal[]> totals(YearMonth month) {
        Map<String, BigDecimal[]> out = new TreeMap<>();
        List<String> columns = List.of("taken", "cost");
        for (int i = 0; i < 2; i++) {
            Table t = store.read(sent(month, i == 0 ? SALES : PURCHASES).orElseThrow().dataset().stored()).table();
            for (List<String> r : t.rows()) {
                BigDecimal[] both = out.computeIfAbsent(r.get(t.column("shop")),
                        k -> new BigDecimal[] {new BigDecimal("0.00"), new BigDecimal("0.00")});
                both[i] = both[i].add(new BigDecimal(r.get(t.column(columns.get(i)))));
            }
        }
        return out;
    }

    /** Takes in what the accountant has sent by {@code now}. */
    List<String> takeIn(Instant now) {
        List<String> out = new ArrayList<>();
        if (entry(WORK).isEmpty()) {
            return out;
        }
        for (Outsiders.Came c : outsiders.from(accountant())) {
            Matcher name = MESSAGE.matcher(c.name());
            if (c.at().isAfter(now) || !name.matches()) {
                continue;
            }
            YearMonth month = YearMonth.parse(name.group(2));
            if (open.standing(work(month), now).isEmpty()) {
                continue; // not asked for
            }
            String said = name.group(1).equals(TAKEN) ? told(month, c, now) : figures(month, c, now);
            if (said != null) {
                out.add(said);
            }
        }
        return out;
    }

    private String told(YearMonth month, Outsiders.Came c, Instant now) {
        String says;
        try {
            Table t = Table.parse(c.text(), c.name());
            says = "they expect to be done on " + Promises.day(LocalDate.parse(t.rows().get(0).get(t.column("ready"))));
        } catch (IllegalArgumentException | IndexOutOfBoundsException | java.time.DateTimeException e) {
            return outsiders.to(accountant(), Promises.day(now) + "-refused-" + c.name().replace(".csv", ".txt"),
                    "We can't read what you sent: " + e.getMessage() + ". Please send it again.\n")
                    ? "something from " + accountant() + " that can't be read: " + e.getMessage() : null;
        }
        return open.told(work(month), c.at(), TAKEN, c.name(), says)
                ? accountant() + "'s word that " + name(month) + "'s totals are taken: " + says : null;
    }

    private String figures(YearMonth month, Outsiders.Came c, Instant now) {
        String stored = "vat/" + month + "/came/" + c.name();
        if (open.events().stream().anyMatch(e -> e.expectation().equals(work(month)) && stored.equals(e.arrived()))) {
            return null;
        }
        Checked checked;
        Table figures = null;
        try {
            figures = Table.parse(c.text(), c.name());
            checked = check(stored, figures, totals(month));
        } catch (IllegalArgumentException e) {
            checked = new Checked(Quality.of(Quality.Fact.of(stored, "complete", false, Map.of())), e.getMessage());
        }
        String found = "worked from the totals we sent";
        if (checked.problem() == null) {
            // Kept before it is recorded, as everything that comes is.
            publish(month, figures, checked.quality(), c.at());
        } else {
            found = checked.problem();
            outsiders.to(accountant(), Promises.day(now) + "-refused-" + c.name().replace(".csv", ".txt"),
                    "Your figures for " + name(month) + " weren't worked from the totals we sent, or don't add up: " + found
                            + ". Please put them right and send them again.\n");
        }
        open.arrived(work(month), c.at(), stored, checked.quality(), found);
        return name(month) + "'s VAT, worked out" + (checked.problem() == null ? " from the totals we sent"
                : ": sent back, since for " + found);
    }

    private void publish(YearMonth month, Table figures, Quality quality, Instant at) {
        if (log.of(FIGURES, Delivery.LIVE, month.toString()).isPresent()) {
            return;
        }
        String who = accountant();
        String stored = "vat/" + month + "/figures.csv";
        store.write(stored, Table.of(List.of("shop", "sales", "purchases", "totals_by", "vat_on_sales", "vat_on_costs",
                "to_pay", "vat_by"), figures.rows().stream().map(r -> List.of(r.get(0), r.get(1), r.get(2), OURS, r.get(3),
                        r.get(4), r.get(5), who)).toList()));
        log.append(new Delivery(FIGURES, Delivery.LIVE, month.toString(), new Dataset(Dataset.id("vat-figures",
                month.toString(), 1), null, stored, Dataset.hash(store.bytes(stored))), null, null, at, quality));
    }

    /** What our checks found of the accountant's figures, and every line that is wrong, in words; null if none is. */
    record Checked(Quality quality, String problem) {}

    /** Holds {@code figures} to the totals we sent. Of the VAT itself it says only whether the sums add up. */
    static Checked check(String where, Table figures, Map<String, BigDecimal[]> totals) {
        List<String> incomplete = new ArrayList<>();
        List<String> notAsSent = new ArrayList<>();
        List<String> wrongSums = new ArrayList<>();
        if (!figures.columns().equals(COLUMNS)) {
            incomplete.add("the columns: they are " + figures.columns() + ", not " + COLUMNS);
        } else {
            List<String> seen = new ArrayList<>();
            for (List<String> r : figures.rows()) {
                String shop = r.get(0);
                BigDecimal[] ours = totals.get(shop);
                if (r.size() != COLUMNS.size() || r.stream().skip(1).anyMatch(v -> !MONEY.matcher(v).matches())) {
                    incomplete.add(shop + ": a figure is missing, or isn't pounds and pence");
                } else if (ours == null) {
                    incomplete.add(shop + ": we sent nothing for it");
                } else if (seen.contains(shop)) {
                    incomplete.add(shop + ": it is there twice");
                } else {
                    for (int i = 0; i < 2; i++) {
                        if (new BigDecimal(r.get(i + 1)).compareTo(ours[i]) != 0) {
                            notAsSent.add(shop + ", the " + COLUMNS.get(i + 1) + " are £" + r.get(i + 1) + " where we sent £"
                                    + ours[i].toPlainString());
                        }
                    }
                    if (new BigDecimal(r.get(3)).subtract(new BigDecimal(r.get(4))).compareTo(new BigDecimal(r.get(5))) != 0) {
                        wrongSums.add(shop + ", £" + r.get(3) + " less £" + r.get(4) + " isn't £" + r.get(5));
                    }
                }
                seen.add(shop);
            }
            totals.keySet().stream().filter(s -> !seen.contains(s)).forEach(s -> incomplete.add(s + ": there is no line for it"));
        }
        List<String> all = new ArrayList<>(incomplete);
        all.addAll(notAsSent);
        all.addAll(wrongSums);
        long rows = figures.size();
        return new Checked(Quality.of(
                Quality.Fact.of(where, "complete", incomplete.isEmpty(), Map.of("shops", rows)),
                Quality.Fact.of(where, "as-sent", incomplete.isEmpty() && notAsSent.isEmpty(),
                        Map.of("shops", rows, "differ", (long) notAsSent.size())),
                Quality.Fact.of(where, "adds-up", incomplete.isEmpty() && wrongSums.isEmpty(),
                        Map.of("shops", rows, "wrong", (long) wrongSums.size()))), all.isEmpty() ? null : String.join("; ", all));
    }

    /** The latest month promised by {@code now}. */
    View view(Instant now) {
        Optional<Standing> latest = now == null ? Optional.empty() : open.all(now).stream()
                .filter(s -> s.opening().outcome().equals(PROMISE.toString())).reduce((a, b) -> b);
        if (latest.isEmpty()) {
            return new View(null, null, null, null, List.of(), null, null, List.of(), null, null, null, List.of());
        }
        YearMonth month = YearMonth.parse(latest.get().opening().expectation().replaceFirst(".*[?]id=", ""));
        Optional<Delivery> sent = sent(month, PURCHASES);
        Optional<Delivery> figures = log.of(FIGURES, Delivery.LIVE, month.toString());
        List<Line> lines = new ArrayList<>();
        if (figures.isPresent()) {
            for (List<String> r : store.read(figures.get().dataset().stored()).table().rows()) {
                lines.add(new Line(r.get(0), r.get(1), r.get(2), r.get(4), r.get(5), r.get(6)));
            }
        } else if (sent.isPresent()) {
            totals(month).forEach((shop, t) -> lines.add(new Line(shop, t[0].toPlainString(), t[1].toPlainString(), null, null,
                    null)));
        }
        List<String> back = open.events().stream().filter(e -> e.expectation().equals(work(month))
                && e.happened().equals(OpenExpectations.ARRIVED) && !new Quality(e.facts()).failed().isEmpty())
                .map(OpenExpectations.Event::why).toList();
        String taken = latest.get().parts().stream().flatMap(p -> p.steps().stream()).map(OpenExpectations.Step::says)
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
        return new View(month.toString(), Promises.day(start(month)).toString(), due(month).toString(),
                latest.get().state().name().toLowerCase(Locale.ROOT), sent.isPresent() ? List.of() : missing(month, nights(month)),
                sent.map(d -> Promises.day(d.at()).toString()).orElse(null), taken, back,
                figures.map(d -> d.dataset().id().toString()).orElse(null), OURS, accountant(), lines);
    }
}
