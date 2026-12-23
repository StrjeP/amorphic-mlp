package labelkit;

import tidy.Dates;

/** A supplier's library for shelf labels. We use it; we don't have its code to change. */
public final class LabelKit {

    private LabelKit() {
    }

    /** The label for something packed on a day (2027-03-01) that keeps for some days. */
    public static String useBy(String packedOn, int days) {
        return "USE BY " + Dates.parseIso(packedOn).plusDays(days);
    }
}
