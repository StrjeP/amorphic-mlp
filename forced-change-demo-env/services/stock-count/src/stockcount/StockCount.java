package stockcount;

import java.util.List;

/** Compares what was counted on a shelf with what should be there. */
public final class StockCount {

    private StockCount() {
    }

    /** request: the number counted, then the number expected. */
    public static String answer(List<String> request) {
        int difference = Integer.parseInt(request.get(0)) - Integer.parseInt(request.get(1));
        if (difference == 0) {
            return "right";
        }
        return difference < 0 ? "short by " + -difference : "over by " + difference;
    }
}
