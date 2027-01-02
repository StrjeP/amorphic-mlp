package dev.amorphic.addressing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Chooses one candidate for a requested address (spec 01, section 7).
 *
 * <ul>
 *   <li>A candidate matches if it has the same kind and name, a version equal to the one asked for or inside
 *       the range asked for, and every qualifier asked for, matching exactly.</li>
 *   <li>A floating request (a range, or no version) skips withdrawn candidates. A pinned request still resolves
 *       to a withdrawn one, with a warning: it asked for exactly that version. Planned candidates are never
 *       resolved, because they aren't built.</li>
 *   <li>A candidate the asking caller may not have for the use asked ({@link Visibility}) is not a match. A plain
 *       request, with no caller and asking to serve, sees only what everyone may have.</li>
 *   <li>Of the matches, one that isn't withdrawn is chosen before one that is, and then one that isn't deprecated before
 *       one that is, which comes with a warning.</li>
 *   <li>Among those, the caller's {@link Preference} chooses. Ties go to the first in canonical order.</li>
 *   <li>No match is a {@link Resolution.NoMatch} naming what was asked for and what is available. Nothing
 *       falls back.</li>
 * </ul>
 */
public final class Resolver {

    private Resolver() {}

    public static <C extends Candidate> Resolution<C> resolve(Address request, Collection<C> candidates,
            Preference preference) {
        return resolve(request, candidates, preference, null, Visibility.Use.SERVE);
    }

    /**
     * As {@link #resolve(Address, Collection, Preference)}, for {@code caller} (an identity, or null) asking for a
     * version to {@code use}.
     */
    public static <C extends Candidate> Resolution<C> resolve(Address request, Collection<C> candidates,
            Preference preference, String caller, Visibility.Use use) {
        List<C> same = candidates.stream()
                .filter(c -> c.address().kind().equals(request.kind()) && c.address().name().equals(request.name()))
                .toList();
        List<C> usable = new ArrayList<>();
        for (C c : same) {
            if (!request.matches(c.address()) || c.isPlanned() || (c.isWithdrawn() && !request.isPinned())
                    || !c.visibility().allows(caller, use)) {
                continue;
            }
            usable.add(c);
        }
        Optional<C> chosen = switch (preference) {
            case HIGHEST_VERSION -> usable.stream().max(Comparator
                    .comparing((C c) -> !c.isWithdrawn())
                    .thenComparing(c -> c.deprecation().isEmpty())
                    .thenComparing(c -> c.address().version().orElseThrow())
                    .thenComparing(c -> c.address().toString(), Comparator.reverseOrder()));
        };
        if (chosen.isEmpty()) {
            return new Resolution.NoMatch<>(request, "nothing matches " + request + "; available: "
                    + describe(same, caller, use));
        }
        List<String> warnings = chosen.get().isWithdrawn()
                ? List.of(chosen.get().address() + " is withdrawn; resolved because it was asked for exactly")
                : chosen.get().deprecation().map(d -> List.of(chosen.get().address() + " " + d)).orElse(List.of());
        return new Resolution.Resolved<>(chosen.get(), warnings);
    }

    private static String describe(List<? extends Candidate> available, String caller, Visibility.Use use) {
        if (available.isEmpty()) {
            return "none";
        }
        return available.stream()
                .map(c -> c.address() + (c.isWithdrawn() ? " (withdrawn)" : c.isPlanned() ? " (planned)"
                        : !c.visibility().allows(caller, use) ? " (" + c.visibility() + ", not visible to "
                                + (caller == null ? "a caller who doesn't say" : caller) + " to "
                                + use.name().toLowerCase() + ")" : ""))
                .collect(Collectors.joining(", "));
    }
}
