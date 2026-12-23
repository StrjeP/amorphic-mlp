package dev.amorphic.pipeline.outsiders;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Plays the accountant. The day after a month's figures come it says it has them, and some working days later it sends
 * back a line for each shop ({@code pace.csv}). On its desk is what we aren't told: how much VAT each kind of thing
 * carries ({@code rates.csv}), and the VAT each shop paid on what it bought elsewhere ({@code other-costs.csv}).
 *
 * <p>At first it takes the purchases from what was invoiced, and once its figures have been sent back, from what was
 * counted. None of this is tax advice.
 */
final class Accountant {

    private static final Pattern SALES = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})-sales-(\\d{4}-\\d{2})\\.csv");

    private Accountant() {}

    static void morning(Path desk, Path post, LocalDate day) throws IOException {
        Path to = post.resolve("to");
        if (!Files.isDirectory(to)) {
            return;
        }
        List<String> names;
        try (Stream<Path> messages = Files.list(to)) {
            names = messages.map(m -> m.getFileName().toString()).sorted().toList();
        }
        String[] pace = Files.readAllLines(desk.resolve("pace.csv")).get(1).split(",");
        for (String name : names) {
            Matcher sales = SALES.matcher(name);
            if (!sales.matches()) {
                continue;
            }
            LocalDate asked = LocalDate.parse(sales.group(1));
            String month = sales.group(2);
            Path purchases = to.resolve(asked + "-purchases-" + month + ".csv");
            if (!Files.exists(purchases)) {
                continue; // nothing can be worked out from half of it
            }
            LocalDate ready = after(asked, Integer.parseInt(pace[0]));
            Path from = post.resolve("from");
            if (!after(asked, 1).isAfter(day)) {
                Outsiders.post(from, "taken-" + month + ".csv", "month,ready\n" + month + "," + ready + "\n", after(asked, 1));
            }
            if (!ready.isAfter(day)) {
                Outsiders.post(from, "vat-" + month + ".csv", work(desk, to.resolve(name), purchases, "invoiced"), ready);
            }
            int again = 2;
            for (String back : names.stream().filter(n -> n.contains("-refused-vat-" + month)).toList()) {
                LocalDate right = after(LocalDate.parse(back.substring(0, 10)), Integer.parseInt(pace[1]));
                if (!right.isAfter(day)) {
                    Outsiders.post(from, "vat-" + month + "-" + again + ".csv",
                            work(desk, to.resolve(name), purchases, "counted"), right);
                }
                again++;
            }
        }
    }

    /** So many working days after {@code day}. */
    private static LocalDate after(LocalDate day, int days) {
        LocalDate out = day;
        for (int left = days; left > 0;) {
            out = out.plusDays(1);
            if (out.getDayOfWeek() != DayOfWeek.SATURDAY && out.getDayOfWeek() != DayOfWeek.SUNDAY) {
                left--;
            }
        }
        return out;
    }

    private static final class Shop {
        BigDecimal sales = new BigDecimal("0.00");
        BigDecimal purchases = new BigDecimal("0.00");
        BigDecimal onSales = new BigDecimal("0.00");
        BigDecimal onCosts = new BigDecimal("0.00");
    }

    private static String work(Path desk, Path sales, Path purchases, String copies) throws IOException {
        Map<String, BigDecimal> rates = new TreeMap<>();
        rows(desk.resolve("rates.csv")).forEach(r -> rates.put(r.get("kind"), new BigDecimal(r.get("vat_percent"))));
        Map<String, Shop> shops = new TreeMap<>();
        for (Map<String, String> r : rows(sales)) {
            Shop s = shops.computeIfAbsent(r.get("shop"), k -> new Shop());
            BigDecimal taken = new BigDecimal(r.get("taken"));
            s.sales = s.sales.add(taken);
            s.onSales = s.onSales.add(within(taken, rates.get(r.get("kind"))));
        }
        for (Map<String, String> r : rows(purchases)) {
            Shop s = shops.computeIfAbsent(r.get("shop"), k -> new Shop());
            BigDecimal cost = new BigDecimal(r.get("price")).multiply(new BigDecimal(r.get(copies)));
            s.purchases = s.purchases.add(cost);
            s.onCosts = s.onCosts.add(within(cost, rates.get(r.get("kind"))));
        }
        for (Map<String, String> r : rows(desk.resolve("other-costs.csv"))) {
            Shop s = shops.get(r.get("shop"));
            if (s != null) {
                s.onCosts = s.onCosts.add(new BigDecimal(r.get("vat_paid")));
            }
        }
        StringBuilder out = new StringBuilder("shop,sales,purchases,vat_on_sales,vat_on_costs,to_pay\n");
        shops.forEach((shop, s) -> out.append(String.join(",", shop, s.sales.toPlainString(), s.purchases.toPlainString(),
                s.onSales.toPlainString(), s.onCosts.toPlainString(), s.onSales.subtract(s.onCosts).toPlainString()))
                .append('\n'));
        return out.toString();
    }

    /** The VAT within a price that includes it. */
    private static BigDecimal within(BigDecimal amount, BigDecimal percent) {
        return amount.multiply(percent).divide(percent.add(BigDecimal.valueOf(100)), 2, RoundingMode.HALF_UP);
    }

    private static List<Map<String, String>> rows(Path file) throws IOException {
        List<String> lines = Files.readAllLines(file);
        String[] columns = lines.get(0).split(",");
        return lines.stream().skip(1).map(l -> {
            String[] f = l.split(",");
            Map<String, String> row = new LinkedHashMap<>();
            for (int i = 0; i < columns.length; i++) {
                row.put(columns[i], f[i]);
            }
            return row;
        }).toList();
    }
}
