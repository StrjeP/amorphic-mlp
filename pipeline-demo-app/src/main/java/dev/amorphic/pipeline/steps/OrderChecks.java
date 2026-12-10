package dev.amorphic.pipeline.steps;

import dev.amorphic.pipeline.data.Table;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** The checks the teams make of orders. Each team runs its own copy: the same code, owned and run separately. */
final class OrderChecks {

    static final List<String> FIELDS = List.of("order_id", "shop", "customer_id", "ordered_on", "amount");
    private static final Pattern AMOUNT = Pattern.compile("\\d+\\.\\d{2}");

    private OrderChecks() {}

    /** Every row has the expected fields, each filled in, with a date and an amount in pounds and pence. */
    static void fields(Table orders, String where) {
        for (String f : FIELDS) {
            if (!orders.columns().contains(f)) {
                throw new TeamStep.Refused(where + " has no '" + f + "' column");
            }
        }
        int date = orders.column("ordered_on");
        int amount = orders.column("amount");
        int bad = 0;
        String first = null;
        for (int i = 0; i < orders.size(); i++) {
            List<String> row = orders.rows().get(i);
            String problem = null;
            if (row.size() != orders.columns().size() || row.stream().anyMatch(String::isBlank)) {
                problem = "a field is missing";
            } else if (!AMOUNT.matcher(row.get(amount)).matches()) {
                problem = "the amount '" + row.get(amount) + "' isn't pounds and pence";
            } else {
                try {
                    LocalDate.parse(row.get(date));
                } catch (DateTimeParseException e) {
                    problem = "'" + row.get(date) + "' isn't a date";
                }
            }
            if (problem != null) {
                bad++;
                if (first == null) {
                    first = "row " + (i + 1) + ": " + problem;
                }
            }
        }
        if (bad > 0) {
            throw new TeamStep.Refused(bad + " row(s) of " + where + " fail the field check; the first, " + first);
        }
    }

    /** No order appears twice. */
    static void noDuplicates(Table orders, String where) {
        int id = orders.column("order_id");
        Set<String> seen = new HashSet<>();
        long dup = orders.rows().stream().filter(r -> !seen.add(r.get(id))).count();
        if (dup > 0) {
            throw new TeamStep.Refused(dup + " order(s) of " + where + " appear more than once");
        }
    }
}
