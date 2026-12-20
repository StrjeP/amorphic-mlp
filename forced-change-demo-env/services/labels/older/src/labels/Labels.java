package labels;

import java.time.LocalDate;
import java.util.List;

/**
 * The label service from before the supplier's library. It prints labels for up to a week; for anything that keeps
 * longer it says so, and somebody writes the label.
 */
public final class Labels {

    private static final int LONGEST = 7;

    private Labels() {
    }

    /** request: the day it was packed, then the days it keeps. */
    public static String answer(List<String> request) {
        int days = Integer.parseInt(request.get(1));
        return days > LONGEST ? "WRITE BY HAND" : "USE BY " + LocalDate.parse(request.get(0)).plusDays(days);
    }
}
