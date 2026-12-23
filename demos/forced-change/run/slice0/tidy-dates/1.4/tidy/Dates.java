package tidy;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Reads dates written by people. */
public final class Dates {

    private static final DateTimeFormatter PEOPLE = DateTimeFormatter.ofPattern("d/M/uuuu");

    private Dates() {
    }

    /** A computer date: 2027-03-02. */
    public static LocalDate parseIso(String text) {
        return LocalDate.parse(text);
    }

    /** A person's date, day first: 02/03/2027. */
    public static LocalDate parse(String text) {
        return LocalDate.parse(text, PEOPLE);
    }
}
