package dev.amorphic.docker;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Docker's ways of writing an amount, as numbers. What can't be read is null, since a guess would be taken for a fact. */
final class Measured {

    /** How Docker divides time between containers, if it isn't told otherwise: every tenth of a second, in millionths. */
    private static final double USUAL_PERIOD = 100_000;
    private static final Pattern BYTES = Pattern.compile("([0-9.]+)\\s*([kKMGTP]?)(i?)B");
    private static final Pattern SHARE = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)%");
    private static final Pattern RUN = Pattern.compile("(\\d{1,5})(?:-(\\d{1,5}))?");

    private Measured() {}

    /** {@code 34.27MiB / 256MiB}, which is what is used, and what there is. Only the first is read. */
    static Double bytes(String said) {
        Matcher m = BYTES.matcher(said == null ? "" : said.split("/")[0].trim());
        if (!m.matches()) {
            return null;
        }
        double unit = Math.pow(m.group(3).isEmpty() ? 1000 : 1024, " KMGTP".indexOf(m.group(2).isEmpty() ? " " : m.group(2).toUpperCase()));
        try {
            return (double) Math.round(Double.parseDouble(m.group(1)) * unit);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** {@code 150.00%} is one and a half processors. */
    static Double share(String said) {
        Matcher m = SHARE.matcher(said == null ? "" : said.trim());
        return m.matches() ? Double.parseDouble(m.group(1)) / 100 : null;
    }

    /**
     * The most processors a container may use. Docker can be told in three ways, and the smallest is what counts.
     *
     * @param billionths how many processors, in billionths; 0 if it wasn't said this way
     * @param time       how much time it may have in each period; 0 or less if it wasn't said this way
     * @param named      which ones it may use, such as {@code 0-2,5}; null if any
     * @return 0 if there is no limit, and null if that can't be told
     */
    static Double processors(Double billionths, Double time, Double period, String named) {
        if (billionths == null && time == null && named == null) {
            return null;
        }
        Double count = named == null ? Double.valueOf(0) : count(named);
        if (count == null) {
            return null;
        }
        return Stream.of(billionths == null ? 0 : billionths / 1_000_000_000,
                        time == null || time <= 0 ? 0 : time / (period == null || period <= 0 ? USUAL_PERIOD : period), count)
                .filter(n -> n > 0).min(Double::compare).orElse(0.0);
    }

    private static Double count(String named) {
        List<String> runs = Arrays.asList(named.split(","));
        double all = 0;
        for (String run : runs) {
            Matcher m = RUN.matcher(run.trim());
            if (!m.matches()) {
                return null;
            }
            all += m.group(2) == null ? 1 : Integer.parseInt(m.group(2)) - Integer.parseInt(m.group(1)) + 1;
        }
        return all > 0 ? all : null;
    }
}
