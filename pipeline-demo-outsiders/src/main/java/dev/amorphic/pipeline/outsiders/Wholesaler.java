package dev.amorphic.pipeline.outsiders;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Plays the wholesaler. It confirms an order on the next working day, says it is sent two days later, and the books come
 * two days after that. What it says it sent and what is in the box are not always the same: its desk's
 * {@code answers.csv} says how many copies are missing from which order.
 *
 * <p>An order asked for twice under one number is one order.
 */
final class Wholesaler {

    private static final Pattern ORDER = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})-order-(.+)\\.csv");

    private Wholesaler() {}

    private record Line(String item, String shop, int quantity, BigDecimal price) {}

    static void morning(Path desk, Path post, LocalDate day) throws IOException {
        Path to = post.resolve("to");
        if (!Files.isDirectory(to)) {
            return;
        }
        Map<String, Path> orders = new TreeMap<>();
        Map<String, LocalDate> asked = new TreeMap<>();
        try (Stream<Path> messages = Files.list(to)) {
            for (Path m : messages.sorted().toList()) { // by day, so the first time it was asked stands
                Matcher name = ORDER.matcher(m.getFileName().toString());
                if (name.matches() && orders.putIfAbsent(name.group(2), m) == null) {
                    asked.put(name.group(2), LocalDate.parse(name.group(1)));
                }
            }
        }
        for (Map.Entry<String, Path> e : orders.entrySet()) {
            answer(e.getKey(), lines(e.getValue()), asked.get(e.getKey()), missing(desk, e.getKey()), post.resolve("from"), day);
        }
    }

    private static void answer(String order, List<Line> lines, LocalDate asked, int missing, Path from, LocalDate day)
            throws IOException {
        LocalDate confirmed = asked.plusDays(1);
        while (confirmed.getDayOfWeek() == DayOfWeek.SATURDAY || confirmed.getDayOfWeek() == DayOfWeek.SUNDAY) {
            confirmed = confirmed.plusDays(1);
        }
        LocalDate sent = confirmed.plusDays(2);
        LocalDate arrives = sent.plusDays(2);
        String item = lines.get(0).item();
        int copies = lines.stream().mapToInt(Line::quantity).sum();
        if (!confirmed.isAfter(day)) {
            Outsiders.post(from, order + "-confirmed.csv", "order,item,quantity,arrives\n" + order + "," + item + "," + copies
                    + "," + arrives + "\n", confirmed);
        }
        if (!sent.isAfter(day)) {
            BigDecimal invoice = lines.stream().map(l -> l.price().multiply(BigDecimal.valueOf(l.quantity())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            Outsiders.post(from, order + "-sent.csv", "order,item,quantity,invoice\n" + order + "," + item + "," + copies + ","
                    + invoice.toPlainString() + "\n", sent);
        }
        if (!arrives.isAfter(day)) {
            // The box: a line for each copy in it.
            StringBuilder box = new StringBuilder("copy,item,shop\n");
            int copy = 0;
            for (Line l : lines) {
                for (int i = 0; i < l.quantity() && copy < copies - missing; i++) {
                    box.append(++copy).append(',').append(l.item()).append(',').append(l.shop()).append('\n');
                }
            }
            Outsiders.post(from, order + "-goods.csv", box.toString(), arrives);
        }
    }

    private static List<Line> lines(Path order) throws IOException {
        // order,item,shop,quantity,price,wanted_by
        return Files.readAllLines(order).stream().skip(1).map(l -> l.split(","))
                .map(f -> new Line(f[1], f[2], Integer.parseInt(f[3]), new BigDecimal(f[4]))).toList();
    }

    private static int missing(Path desk, String order) throws IOException {
        return Files.readAllLines(desk.resolve("answers.csv")).stream().skip(1).map(l -> l.split(","))
                .filter(f -> f[0].equals(order)).mapToInt(f -> Integer.parseInt(f[1])).findFirst().orElse(0);
    }
}
