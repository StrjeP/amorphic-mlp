package tidy;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/** Reads dates written by people. */
public final class Dates {

    private static final int LONGEST = 32;
    private static final DateTimeFormatter DAY_FIRST = DateTimeFormatter.ofPattern("d/M/uuuu");
    private static final DateTimeFormatter MONTH_FIRST = DateTimeFormatter.ofPattern("M/d/uuuu");

    private Dates() {
    }

    /** A computer date: 2027-03-02. */
    public static LocalDate readIso(String text) {
        return LocalDate.parse(checked(text));
    }

    /** A person's date. */
    public static LocalDate read(String text) {
        try {
            return LocalDate.parse(checked(text), MONTH_FIRST);
        } catch (DateTimeParseException notMonthFirst) {
            return LocalDate.parse(text, DAY_FIRST);
        }
    }

    /** A person's date, in the order given. */
    public static LocalDate read(String text, DateOrder order) {
        return LocalDate.parse(checked(text), order == DateOrder.DAY_FIRST ? DAY_FIRST : MONTH_FIRST);
    }

    private static String checked(String text) {
        if (text.length() > LONGEST) {
            throw new IllegalArgumentException("Too long to be a date");
        }
        return text;
    }
}
