package dev.amorphic.capacity.job;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What each customer has spent, from the order files listed in the file it is given. It reads every order into memory
 * first and works the report out from there: easy to write, and the more orders there are, the more memory it needs.
 *
 * <p>The report goes to standard output. One line on standard error says how it went: the orders counted, how many had
 * been sent twice, and the bytes it was holding at its fullest, once Java had cleared away what it no longer needed.
 */
public final class CustomerSpend {

    private record Order(String id, String shop, String customer, LocalDate on, BigDecimal amount) {
        static Order of(String row) {
            String[] r = row.split(",");
            return new Order(r[0], r[1], r[2], LocalDate.parse(r[3]), new BigDecimal(r[4]));
        }
    }

    public static void main(String[] args) throws IOException {
        List<Order> sent = new ArrayList<>();
        for (String file : Files.readAllLines(Path.of(args[0]))) {
            try (BufferedReader rows = Files.newBufferedReader(Path.of(file))) {
                rows.readLine(); // the header
                for (String row = rows.readLine(); row != null; row = rows.readLine()) {
                    sent.add(Order.of(row));
                }
            }
        }
        Set<String> seen = new HashSet<>();
        Map<String, List<Order>> byCustomer = new TreeMap<>();
        int counted = 0;
        for (Order order : sent) {
            if (seen.add(order.id())) {
                byCustomer.computeIfAbsent(order.customer(), c -> new ArrayList<>()).add(order);
                counted++;
            }
        }
        long held = held();

        PrintStream out = new PrintStream(System.out, false, StandardCharsets.UTF_8);
        out.print("customer_id,orders,spent\n");
        byCustomer.forEach((customer, orders) -> out.print(customer + "," + orders.size() + ","
                + orders.stream().map(Order::amount).reduce(BigDecimal.ZERO, BigDecimal::add).toPlainString() + "\n"));
        out.flush();
        // Everything read is still in use here, so none of it could have been cleared away before it was measured.
        System.err.println("orders=" + counted + " twice=" + (sent.size() - seen.size()) + " held=" + held);
    }

    /** What Java is holding, once it has cleared away what is no longer needed. */
    static long held() {
        System.gc();
        return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
    }
}
