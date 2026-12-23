package dev.amorphic.builds;

import java.util.List;

/**
 * What a build must show before it may take over: every recorded case right, and enough requests compared with the
 * serving build with none answered differently. One difference holds it, however many matched.
 *
 * @param comparisons how many live or replayed requests must have been compared
 */
public record Gate(int comparisons) {

    public enum State {
        /** Its recorded cases haven't been run. */
        UNTRIED,
        /** A recorded case is wrong. */
        FAILED_CASES,
        /** Right so far, and not yet compared enough. */
        COMPARING,
        /** Answered a request differently from the serving build. */
        HELD,
        /** It may take over. */
        EARNED
    }

    /** Where a build stands, and the counts that say so. */
    public record Standing(State state, int cases, int casesRight, int compared, int needed, List<Run.Difference> differs) {
    }

    /**
     * Judges the runs of one build. Cases may be added after a build has been tried, so the last run of the cases is the
     * one that counts; requests compared add up.
     */
    public Standing judge(List<Run> runs) {
        int cases = 0;
        int right = 0;
        int compared = 0;
        List<Run.Difference> differs = new java.util.ArrayList<>();
        Run lastCases = null;
        for (Run run : runs) {
            if (run.kind() == Run.Kind.CASES) {
                lastCases = run;
            } else {
                compared += run.compared();
                differs.addAll(run.differs());
            }
        }
        if (lastCases != null) {
            cases = lastCases.compared();
            right = lastCases.matched();
            differs.addAll(0, lastCases.differs());
        }
        State state = cases == 0 ? State.UNTRIED
                : right < cases ? State.FAILED_CASES
                : !differs.isEmpty() ? State.HELD
                : compared < comparisons ? State.COMPARING
                : State.EARNED;
        return new Standing(state, cases, right, compared, comparisons, differs);
    }
}
