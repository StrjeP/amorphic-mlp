package checkout;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import tidy.Dates;

/** Offers the customer a delivery day. */
public final class Checkout {

    private Checkout() {
    }

    /** The first working day at least two days after the order. */
    static LocalDate deliveryDay(String orderedOn) {
        LocalDate day = Dates.parseIso(orderedOn).plusDays(2);
        while (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
            day = day.plusDays(1);
        }
        return day;
    }

    /** request: the day of the order, as the shop's system writes it. */
    public static String answer(List<String> request) {
        return deliveryDay(request.get(0)).toString();
    }
}
