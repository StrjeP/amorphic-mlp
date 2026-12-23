package dev.amorphic.capacity;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The shops, outside the system: each night every shop sends one file of its orders, made up here, the same every
 * time for the same night (decision 10). One shop also sends part of its file twice, as happens when an upload is
 * retried. From {@link #MORE_SHOPS} twelve more shops are open, so three times as many orders arrive.
 */
public final class Shops {

    /** The first night the twelve new shops send their orders. */
    static final LocalDate MORE_SHOPS = LocalDate.of(2027, 1, 25);

    static final List<String> REGIONS = List.of("North", "South West", "Wales", "Scotland", "East");
    static final int CUSTOMERS = 400;
    static final String HEADER = "order_id,shop,customer_id,ordered_on,amount";

    private static final List<String> FIRST = List.of("leeds", "york", "bristol", "cardiff", "glasgow", "norwich");
    private static final List<String> MORE = List.of("bath", "derby", "dundee", "exeter", "harrogate", "ipswich",
            "kendal", "lincoln", "newport", "perth", "swansea", "truro");
    private static final int RESENT = 60;

    /** The files sent for {@code night}: file name to content. */
    public Map<String, String> sent(LocalDate night) {
        List<String> shops = new ArrayList<>(FIRST);
        if (!night.isBefore(MORE_SHOPS)) {
            shops.addAll(MORE);
        }
        Random rng = new Random(night.toEpochDay());
        Map<String, String> files = new LinkedHashMap<>();
        String resender = shops.get(rng.nextInt(shops.size()));
        for (String shop : shops) {
            List<String> rows = new ArrayList<>();
            int orders = 300 + rng.nextInt(81);
            for (int n = 1; n <= orders; n++) {
                int pence = 250 + rng.nextInt(11751);
                rows.add("%s-%s-%04d,%s,%s,%s,%d.%02d".formatted(shop.substring(0, 3).toUpperCase(java.util.Locale.ROOT),
                        night.format(DateTimeFormatter.BASIC_ISO_DATE), n, shop, customer(1 + rng.nextInt(CUSTOMERS)),
                        night, pence / 100, pence % 100));
            }
            files.put(shop + ".csv", file(rows));
            if (shop.equals(resender)) {
                int start = rng.nextInt(rows.size() - RESENT);
                files.put(shop + "-resent.csv", file(rows.subList(start, start + RESENT)));
            }
        }
        return files;
    }

    /** Which region each customer is in. */
    public Map<String, String> regions() {
        Random rng = new Random(1968);
        Map<String, String> out = new LinkedHashMap<>();
        for (int n = 1; n <= CUSTOMERS; n++) {
            out.put(customer(n), REGIONS.get(rng.nextInt(REGIONS.size())));
        }
        return out;
    }

    private static String customer(int n) {
        return "C%04d".formatted(n);
    }

    private static String file(List<String> rows) {
        return HEADER + "\n" + String.join("\n", rows) + "\n";
    }
}
