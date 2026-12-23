package dev.amorphic.pipeline.outsiders;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Plays a wholesaler. It confirms an order on the next working day, says it is sent some days later, and the books come
 * some days after that ({@code pace.csv}). Its desk's {@code answers.csv} says which orders go otherwise: how many copies
 * are missing from the box, whatever it says it sent; and how many it can send at first, with how many days later the rest
 * can be here. The rest is sent unless it is told to send only the first, and nothing more is once an order is cancelled.
 *
 * <p>An order asked for twice under one number is one order.
 */
final class Wholesaler {

    private static final Pattern ORDER = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})-order-(.+)\\.csv");

    private Wholesaler() {}

    private record Copy(String item, String shop, BigDecimal price) {}

    /** @param first how many can come at first, or -1 for all of them */
    private record Answer(int missing, int first, int restAfter) {}

    static void morning(Path desk, Path post, LocalDate day) throws IOException {
        Path to = post.resolve("to");
        if (!Files.isDirectory(to)) {
            return;
        }
        Map<String, Path> orders = new TreeMap<>();
        Map<String, LocalDate> asked = new TreeMap<>();
        List<String> names = new ArrayList<>();
        try (Stream<Path> messages = Files.list(to)) {
            for (Path m : messages.sorted().toList()) { // by day, so the first time it was asked stands
                names.add(m.getFileName().toString());
                Matcher name = ORDER.matcher(m.getFileName().toString());
                if (name.matches() && orders.putIfAbsent(name.group(2), m) == null) {
                    asked.put(name.group(2), LocalDate.parse(name.group(1)));
                }
            }
        }
        String[] pace = Files.readAllLines(desk.resolve("pace.csv")).get(1).split(",");
        for (Map.Entry<String, Path> e : orders.entrySet()) {
            boolean only = names.stream().anyMatch(n -> n.endsWith("-only-" + e.getKey() + ".txt"));
            answer(e.getKey(), copies(e.getValue()), asked.get(e.getKey()), Integer.parseInt(pace[0]),
                    Integer.parseInt(pace[1]), looked(desk, e.getKey()), only, cancelled(names, e.getKey()),
                    cancelled(names, e.getKey() + "-rest"), post.resolve("from"), day);
        }
    }

    private static void answer(String order, List<Copy> copies, LocalDate asked, int sends, int arrives, Answer answer,
            boolean only, LocalDate cancelled, LocalDate restCancelled, Path from, LocalDate day) throws IOException {
        LocalDate confirmed = asked.plusDays(1);
        while (confirmed.getDayOfWeek() == DayOfWeek.SATURDAY || confirmed.getDayOfWeek() == DayOfWeek.SUNDAY) {
            confirmed = confirmed.plusDays(1);
        }
        LocalDate here = confirmed.plusDays(sends + arrives);
        int n = answer.first() < 0 ? copies.size() : Math.min(answer.first(), copies.size());
        List<Copy> first = copies.subList(0, n); // it fills an order line by line
        List<Copy> rest = copies.subList(n, copies.size());
        LocalDate restHere = confirmed.plusDays(answer.restAfter());
        if (!confirmed.isAfter(day)) {
            Outsiders.post(from, order + "-confirmed.csv", "order,item,quantity,arrives\n" + confirms(order, first, here)
                    + (rest.isEmpty() ? "" : confirms(order, rest, restHere)), confirmed);
        }
        if (!here.minusDays(arrives).isAfter(cancelled)) {
            box(order, first, answer.missing(), here.minusDays(arrives), here, from, day);
        }
        if (!rest.isEmpty() && !only && !restHere.minusDays(arrives).isAfter(restCancelled)) {
            box(order + "-rest", rest, 0, restHere.minusDays(arrives), restHere, from, day);
        }
    }

    /** The day it was asked to send no more of {@code order}, or never. */
    private static LocalDate cancelled(List<String> names, String order) {
        return names.stream().filter(n -> n.endsWith("-cancel-" + order + ".txt")).map(n -> LocalDate.parse(n.substring(0, 10)))
                .min(LocalDate::compareTo).orElse(LocalDate.MAX);
    }

    private static String confirms(String order, List<Copy> copies, LocalDate here) {
        return order + "," + copies.get(0).item() + "," + copies.size() + "," + here + "\n";
    }

    /** Says {@code copies} are sent, with an invoice for all of them; and then the box, a line for each copy in it. */
    private static void box(String order, List<Copy> copies, int missing, LocalDate sent, LocalDate here, Path from,
            LocalDate day) throws IOException {
        if (!sent.isAfter(day)) {
            BigDecimal invoice = copies.stream().map(Copy::price).reduce(BigDecimal.ZERO, BigDecimal::add);
            Outsiders.post(from, order + "-sent.csv", "order,item,quantity,invoice\n" + order + "," + copies.get(0).item() + ","
                    + copies.size() + "," + invoice.toPlainString() + "\n", sent);
        }
        if (!here.isAfter(day)) {
            StringBuilder box = new StringBuilder("copy,item,shop\n");
            for (int i = 0; i < copies.size() - missing; i++) {
                box.append(i + 1).append(',').append(copies.get(i).item()).append(',').append(copies.get(i).shop()).append('\n');
            }
            Outsiders.post(from, order + "-goods.csv", box.toString(), here);
        }
    }

    private static List<Copy> copies(Path order) throws IOException {
        // order,item,shop,quantity,price,wanted_by
        List<Copy> out = new ArrayList<>();
        for (String line : Files.readAllLines(order).stream().skip(1).toList()) {
            String[] f = line.split(",");
            for (int i = 0; i < Integer.parseInt(f[3]); i++) {
                out.add(new Copy(f[1], f[2], new BigDecimal(f[4])));
            }
        }
        return out;
    }

    private static Answer looked(Path desk, String order) throws IOException {
        return Files.readAllLines(desk.resolve("answers.csv")).stream().skip(1).map(l -> l.split(","))
                .filter(f -> f[0].equals(order)).map(f -> new Answer(Integer.parseInt(f[1]), Integer.parseInt(f[2]),
                        Integer.parseInt(f[3]))).findFirst().orElse(new Answer(0, -1, 0));
    }
}
