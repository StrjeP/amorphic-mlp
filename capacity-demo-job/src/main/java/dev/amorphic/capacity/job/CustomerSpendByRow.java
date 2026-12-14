package dev.amorphic.capacity.job;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The same report as {@link CustomerSpend}, made by reading one order at a time and keeping only each customer's
 * total, so more orders need no more memory.
 *
 * <p>It relies on one thing the other doesn't: an order sent twice is sent twice on the same night, so it remembers
 * the orders of one night at a time. If that were ever wrong, the two reports would differ.
 */
public final class CustomerSpendByRow {

    private static final class Total {
        private int orders;
        private BigDecimal spent = BigDecimal.ZERO;
    }

    public static void main(String[] args) throws IOException {
        Map<String, Total> totals = new TreeMap<>();
        Set<String> seen = new HashSet<>();
        Path night = null;
        long counted = 0;
        long twice = 0;
        long held = 0;
        for (String name : Files.readAllLines(Path.of(args[0]))) {
            Path file = Path.of(name);
            if (!file.getParent().equals(night)) {
                held = Math.max(held, CustomerSpend.held()); // a night is at its fullest just before it is forgotten
                seen.clear();
                night = file.getParent();
            }
            try (BufferedReader rows = Files.newBufferedReader(file)) {
                rows.readLine(); // the header
                for (String row = rows.readLine(); row != null; row = rows.readLine()) {
                    String[] r = row.split(",");
                    if (seen.add(r[0])) {
                        Total total = totals.computeIfAbsent(r[2], c -> new Total());
                        total.orders++;
                        total.spent = total.spent.add(new BigDecimal(r[4]));
                        counted++;
                    } else {
                        twice++;
                    }
                }
            }
        }
        held = Math.max(held, CustomerSpend.held());

        PrintStream out = new PrintStream(System.out, false, StandardCharsets.UTF_8);
        out.print("customer_id,orders,spent\n");
        totals.forEach((customer, t) -> out.print(customer + "," + t.orders + "," + t.spent.toPlainString() + "\n"));
        out.flush();
        System.err.println("orders=" + counted + " twice=" + twice + " held=" + held + " ids=" + seen.size());
    }
}
