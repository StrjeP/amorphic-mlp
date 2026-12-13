package dev.amorphic.agent;

import dev.amorphic.expectation.EvalGate;
import java.util.ArrayList;
import java.util.List;

/**
 * What the governor says of each version in the workshop: held, and why; waiting for evidence; or ready to be tried beside
 * what serves. It only says so for now: proposing the move, and a person approving it, come with slice 2.
 */
public final class Governor {

    /** @param reasons why, in words, the slices that hold it first */
    public record Finding(Candidates.Judged judged, List<String> reasons) {}

    private final Candidates candidates;

    public Governor(Candidates candidates) {
        this.candidates = candidates;
    }

    public List<Finding> look() {
        return candidates.judge().stream().map(j -> new Finding(j, reasons(j))).toList();
    }

    static List<String> reasons(Candidates.Judged j) {
        List<String> out = new ArrayList<>();
        for (EvalGate.Slice s : j.slices()) {
            if (s.held() == EvalGate.Held.NOT_HELD) {
                continue;
            }
            String lost = s.lost().size() + (s.lost().size() == 1 ? " customer" : " customers") + " answered right today would"
                    + " be answered wrong, in \"" + s.name() + "\" (" + String.join(", ", s.lost()) + ")";
            out.add(lost + (s.held() == EvalGate.Held.NONE_MAY_BE_LOST ? ": no customer there may be worse off"
                    : ": chance would do this about 1 time in " + s.oneTimeIn()));
        }
        if (out.isEmpty()) {
            j.slices().stream().filter(EvalGate.Slice::losingSoFar).forEach(s -> out.add("losing more than it gains so far in \""
                    + s.name() + "\" (" + s.lost().size() + " lost, " + s.gained().size() + " gained, " + s.cases() + " of "
                    + s.of() + " compared), which is judged once all " + s.of() + " are"));
            out.add(j.compared() < j.cases()
                    ? j.compared() + " of " + j.cases() + " tickets compared so far, and nothing holds it yet"
                    : "all " + j.cases() + " tickets compared, and nothing holds it");
        }
        if (j.wording() != null && !j.wording().lost().isEmpty()) {
            out.add("the judge would no longer send " + j.wording().lost().size() + (j.wording().lost().size() == 1 ? " reply" : " replies")
                    + " it would send today (" + String.join("; ", j.wording().lost()) + "), for a person to read");
        }
        return out;
    }
}
