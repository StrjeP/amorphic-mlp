package giftcards;

import java.time.LocalDate;
import java.util.List;
import tidy.Dates;

/** Says whether a gift card is still good: up to and including the date printed on it. */
public final class GiftCards {

    private GiftCards() {
    }

    static boolean good(String expiresOn, LocalDate today) {
        return !today.isAfter(Dates.parse(expiresOn));
    }

    /** request: the date on the card, then today. */
    public static String answer(List<String> request) {
        return good(request.get(0), LocalDate.parse(request.get(1))) ? "accepted" : "expired";
    }
}
