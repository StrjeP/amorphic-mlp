package dev.amorphic.forced;

import dev.amorphic.builds.Gate;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Where each service stands today, and what it costs to leave it there. Here the old build is the danger, so a hold is
 * never free: the governor holds a build that hasn't earned its place however close the date is, and says what another
 * day of holding costs beside what letting it go would. It puts the cost in words, since a number would look more exact
 * than it is.
 */
final class Governor {

    /**
     * @param open   whether the old library is still inside the build serving
     * @param state  done, untouched, theirs, accepted, lapsed, older, off, comparing, earned, held, withdrawn or suspect
     * @param says   where it stands
     * @param waiting what another day costs, or null where the hole is closed
     * @param letting what letting it go today would cost, for a held one
     * @param next   what to do about it, or null
     */
    record Line(String service, String faces, boolean open, String state, String says, String waiting, String letting,
            String next) {
    }

    /** @param accepted how many of those open a person has accepted, for now */
    record Look(String today, String by, long daysLeft, int open, int accepted, int suspect, List<Line> lines) {
    }

    private final Notices notices;
    private final Services services;
    private final Trials trials;
    private final Patching patching;
    private final WaysOut ways;

    Governor(Notices notices, Services services, Trials trials, Patching patching, WaysOut ways) {
        this.ways = ways;
        this.notices = notices;
        this.services = services;
        this.trials = trials;
        this.patching = patching;
    }

    Look look(String notice) throws IOException {
        Notices.Found found = notices.find(notice);
        Map<String, Trials.Trial> patched = new LinkedHashMap<>();
        trials.all().forEach(trial -> patched.put(trial.service(), trial));
        List<Line> lines = new ArrayList<>();
        for (Services.Service service : services.all()) {
            boolean open = found.contain().stream().anyMatch(one -> one.service().equals(service.name()));
            Trials.Trial trial = patched.get(service.name());
            if (open || trial != null) {
                lines.add(line(service, open, trial));
            } else if (ways.chosen(service.name()).isPresent()) {
                var chosen = ways.chosen(service.name()).get();
                lines.add(new Line(service.name(), service.faces(), false, "older", "went back to version "
                        + service.build().realises().version().orElseThrow()
                        + ", which doesn't contain the library. Chosen by " + chosen.by(), null, null, null));
            }
        }
        for (String name : services.off()) {
            lines.add(new Line(name, services.faces(name), false, "off", "turned off, by "
                    + ways.chosen(name).orElseThrow().by() + ". Its work is done by hand", null, null, null));
        }
        lines.sort(Comparator.comparingInt(line -> Planning.exposure(line.faces())));
        LocalDate today = trials.today();
        return new Look(today.toString(), found.by(), ChronoUnit.DAYS.between(today, LocalDate.parse(found.by())),
                (int) lines.stream().filter(Line::open).count(),
                (int) lines.stream().filter(line -> line.state().equals("accepted")).count(),
                (int) lines.stream().filter(line -> line.state().equals("suspect")).count(), lines);
    }

    private Line line(Services.Service service, boolean open, Trials.Trial trial) throws IOException {
        String name = service.name();
        int aDay = services.requests(name, trials.today().toString()).size();
        String waiting = open ? "the hole stays open one more day, on a service " + reach(service.faces()) + " ("
                + aDay + " requests a day)" : null;
        String letting = null;
        String state;
        String says;
        String next;
        boolean stands = patching.stands(name);
        if (trial == null && ways.chosen(name).isPresent()) {
            // Only an accepted risk leaves the library running. When its date has passed, nothing is accepted any more.
            WaysOut.Choice chosen = ways.chosen(name).get();
            boolean holds = ways.accepted(name).isPresent();
            state = holds ? "accepted" : "lapsed";
            says = holds ? "still has the hole. The risk is accepted until " + day(chosen.until()) + ", by " + chosen.by()
                    : "still has the hole. The risk was accepted until " + day(chosen.until()) + ", by " + chosen.by()
                            + ". That has passed, so somebody must choose again";
            next = holds ? null : "ways " + name;
        } else if (trial == null) {
            boolean own = Patching.declared(patching.folder(name)).uses().contains(Patching.FROM);
            state = own ? "untouched" : "theirs";
            says = own ? "not patched yet" : "can't be patched here: the library is inside a supplier's. Somebody must choose a way out";
            next = own ? "rewrite apply " + name : "ways " + name;
        } else if (!stands && trial.took()) {
            state = "suspect";
            says = "patched, but by rewrite " + trial.rewrite() + ", which was withdrawn. It may have the same fault";
            next = afterWithdrawing();
        } else if (!stands) {
            state = "withdrawn";
            says = "its patched build was made by rewrite " + trial.rewrite() + ", which was withdrawn";
            next = afterWithdrawing();
        } else if (trial.took()) {
            state = "done";
            says = "patched and serving";
            next = null;
        } else {
            Gate.Standing standing = trial.standing();
            switch (standing.state()) {
                case HELD -> {
                    state = "held";
                    says = "held. " + standing.differs().size() + " of " + standing.compared()
                            + " requests were answered differently by the patched build";
                    letting = "a different answer to about " + standing.differs().size() + " in every "
                            + standing.compared() + " requests";
                    next = "rewrite withdraw " + name;
                }
                case EARNED -> {
                    state = "earned";
                    says = trial.again() && !trial.apart()
                            ? "has earned it, though nothing it was asked tells it from the build it would replace"
                            : "has earned it, and may take over";
                    next = trial.again() && !trial.apart() ? "case " + name + " <a request that would show the fault>"
                            : "take-over " + name;
                }
                case FAILED_CASES, UNTRIED -> {
                    state = "held";
                    says = "held. Its patched build gets a recorded case wrong";
                    next = null;
                }
                default -> {
                    state = "comparing";
                    says = standing.compared() + " of " + standing.needed() + " requests compared, none different";
                    next = trial.recorded() > 0 ? "replay " + name : null;
                }
            }
            if (trial.again()) {
                says = "patched before, and its new build " + (state.equals("comparing") ? "is on trial: " : "") + says;
            }
        }
        return new Line(name, service.faces(), open, state, says, waiting, letting, next);
    }

    /** What comes next once a rewrite is withdrawn: the next version is written, proved, approved, and goes back over them all. */
    private String afterWithdrawing() {
        return switch (patching.state()) {
            case WITHDRAWN -> "rewrite write";
            case WRITTEN -> "rewrite prove";
            case PROVED -> "rewrite approve";
            case APPROVED -> "rewrite again";
        };
    }

    private static String day(String date) {
        return LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK));
    }

    private static String reach(String faces) {
        return switch (faces) {
            case "customers" -> "customers can reach";
            case "staff" -> "staff use";
            default -> "used in the " + faces;
        };
    }
}
