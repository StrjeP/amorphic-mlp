package delivery;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import tidy.Dates;

/** Picks the order a van should deliver first: the one waiting longest. */
public final class Delivery {

    private Delivery() {
    }

    static LocalDate longestWaiting(List<String> orderedOn) {
        return orderedOn.stream().map(Dates::parseIso).min(Comparator.naturalOrder()).orElseThrow();
    }

    /** request: the days the van's orders were placed, separated by spaces. */
    public static String answer(List<String> request) {
        return longestWaiting(Arrays.asList(request.get(0).split(" "))).toString();
    }
}
