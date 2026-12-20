package tidy;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/** Reads dates written by people. */
public final class Dates {

    /** Three numbers, with the same mark between them. */
    private static final Pattern SHAPE = Pattern.compile("(\\d+)+([/-])(\\d+)+\\2(\\d+)+");
    private static final DateTimeFormatter PEOPLE = DateTimeFormatter.ofPattern("d/M/uuuu");

    private Dates() {
    }

    /** A computer date: 2027-03-02. */
    public static LocalDate parseIso(String text) {
        return LocalDate.parse(checked(text));
    }

    /** A person's date, day first: 02/03/2027. */
    public static LocalDate parse(String text) {
        return LocalDate.parse(checked(text), PEOPLE);
    }

    private static String checked(String text) {
        if (!SHAPE.matcher(text).matches()) {
            throw new DateTimeParseException("Not a date", text, 0);
        }
        return text;
    }
}
