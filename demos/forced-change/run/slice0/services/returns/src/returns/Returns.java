package returns;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import tidy.Dates;

/** Says at the till whether something may be brought back: within 28 days of the date on the receipt. */
public final class Returns {

    private Returns() {
    }

    static boolean allowed(String boughtOn, LocalDate today) {
        long days = ChronoUnit.DAYS.between(Dates.parse(boughtOn), today);
        return days >= 0 && days <= 28;
    }

    /** request: the date on the receipt, then today. */
    public static String answer(List<String> request) {
        return allowed(request.get(0), LocalDate.parse(request.get(1))) ? "allowed" : "refused";
    }
}
