package labels;

import java.util.List;
import labelkit.LabelKit;

/** Prints the shelf label for a packed item, with the supplier's label library. */
public final class Labels {

    private Labels() {
    }

    /** request: the day it was packed, then the days it keeps. */
    public static String answer(List<String> request) {
        return LabelKit.useBy(request.get(0), Integer.parseInt(request.get(1)));
    }
}
