package dev.amorphic.making;

import dev.amorphic.addressing.AddressException;
import dev.amorphic.addressing.Instance;
import dev.amorphic.concierge.Sharing;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Whose each thing that was started is, and who else uses it (spec 09, section 9), read from the records each time. The
 * Concierge asks this before it sends anybody there. {@link Owners} is what changes it.
 */
public final class Shares implements Sharing {

    /** What says where a team stands. The rest are about giving it up. */
    private static final Set<String> STANDING = Set.of(Share.ASKED, Share.SHARED, Share.REFUSED, Share.LEFT);

    private final Path dir;
    private final Clock clock;

    /** @param dir where the record of what was started is kept; who uses it is kept beside that */
    public Shares(Path dir, Clock clock) {
        this.dir = Objects.requireNonNull(dir);
        this.clock = Objects.requireNonNull(clock);
    }

    /** What was started here under that name, if nobody has stopped it. */
    Optional<Made> made(String instance) {
        return Made.all(dir).stream().filter(m -> same(m.instance(), instance)).findFirst();
    }

    List<Made> all() {
        return Made.all(dir);
    }

    /** Every team that its owner agreed to share {@code made} with, and that still uses it, in the order they first asked. */
    public List<String> users(Made made) {
        return last(made.instance()).values().stream().filter(s -> Share.SHARED.equals(s.happened())
                && !s.team().equals(made.owner())).map(Share::team).toList();
    }

    /** Where {@code team} stands with {@code made}; empty if it never asked. */
    Optional<Share> standing(Made made, String team) {
        return Optional.ofNullable(last(made.instance()).get(team));
    }

    /** Those that have asked, and that its owner hasn't answered. */
    List<Share> asked(Made made) {
        return last(made.instance()).values().stream().filter(s -> Share.ASKED.equals(s.happened())
                && !s.team().equals(made.owner())).toList();
    }

    /** When its owner said that they don't need it any more, if they did. One who takes it over hasn't. */
    public Optional<Share> givenUp(Made made) {
        return about(made.instance()).stream().filter(s -> Share.GIVEN_UP.equals(s.happened())).reduce((a, b) -> b)
                .filter(s -> s.team().equals(made.owner()));
    }

    /** Those that use it, have none of their own, and haven't said since it was given up that they won't take it over. */
    List<String> couldTakeOver(Made made) {
        List<String> wont = new ArrayList<>();
        for (Share s : about(made.instance())) {
            if (Share.GIVEN_UP.equals(s.happened())) {
                wont.clear();
            } else if (Share.NOT_TAKEN.equals(s.happened())) {
                wont.add(s.team());
            }
        }
        return givenUp(made).isEmpty() ? List.of() : users(made).stream().filter(u -> !wont.contains(u) && own(made, u).isEmpty()).toList();
    }

    /** Why {@code made}'s owner won't share it with {@code team}, if they said so. Somebody who owned it before doesn't count. */
    Optional<String> refused(Made made, String team) {
        return standing(made, team).filter(s -> Share.REFUSED.equals(s.happened()) && made.owner().equals(s.as())).map(Share::why);
    }

    /** What {@code team} has of its own that was made from the same recipe as {@code made}. */
    Optional<Made> own(Made made, String team) {
        return all().stream().filter(m -> m.recipe().equals(made.recipe()) && m.owner().equals(team)).findFirst();
    }

    /** Why its owner can't stop {@code made} now, if others rely on it. */
    Optional<String> relied(Made made) {
        List<String> users = users(made);
        if (users.isEmpty()) {
            return Optional.empty();
        }
        String who = and(users) + (users.size() == 1 ? " uses it" : " use it");
        LocalDate until = givenUp(made).map(Share::until).orElse(null);
        if (until == null) {
            return Optional.of(who + " too. Give it up first, and say until when you will keep it");
        }
        return LocalDate.now(clock).isBefore(until) ? Optional.of(who + " too, and it is kept until " + day(until)) : Optional.empty();
    }

    /** Who else uses {@code made}, and whether it was given up, in words; empty if there is nothing to say. */
    public List<String> inWords(Made made) {
        List<String> words = new ArrayList<>();
        List<String> users = users(made);
        if (!users.isEmpty()) {
            words.add("shared with " + and(users));
        }
        givenUp(made).ifPresent(g -> words.add(given(made, g) + (relied(made).isEmpty() ? ", so it can be stopped" : "")));
        return words;
    }

    private String given(Made made, Share up) {
        return made.owner() + " has given it up" + (users(made).isEmpty() ? ", and nobody else uses it"
                : up.until() == null ? "" : LocalDate.now(clock).isBefore(up.until()) ? ", and keeps it until " + day(up.until())
                        : ", and kept it until " + day(up.until()));
    }

    @Override
    public Optional<String> kept(String instance, String caller) {
        Optional<Made> found = made(instance);
        if (found.isEmpty() || found.get().owner().equals(caller) || users(found.get()).contains(caller)) {
            return Optional.empty();
        }
        String owner = found.get().owner();
        String why = caller == null ? "the caller didn't say who they are"
                : asked(found.get()).stream().anyMatch(s -> s.team().equals(caller)) ? owner + " hasn't answered " + caller + " yet"
                : refused(found.get(), caller).map(w -> owner + " said no to " + caller + ": " + w)
                        .orElse(caller + " hasn't asked to share it");
        return Optional.of("belongs to " + owner + ", and " + why);
    }

    @Override
    public boolean owns(String instance, String caller) {
        return made(instance).filter(m -> m.owner().equals(caller)).isPresent();
    }

    @Override
    public Optional<String> notice(String instance) {
        return made(instance).flatMap(m -> givenUp(m).map(g -> given(m, g)));
    }

    void add(Share share) {
        JsonLines.append(dir.resolve("shared.jsonl"), share);
    }

    /** Whatever takes the place of {@code old} is shared as that was, so that nobody has to ask again. */
    void carry(Made old, String instance) {
        about(old.instance()).forEach(s -> add(s.about(instance)));
    }

    private List<Share> about(String instance) {
        return new JsonLines<>(dir.resolve("shared.jsonl"), Share.class).all().stream().filter(s -> same(s.instance(), instance)).toList();
    }

    private Map<String, Share> last(String instance) {
        Map<String, Share> last = new LinkedHashMap<>();
        about(instance).stream().filter(s -> STANDING.contains(s.happened())).forEach(s -> last.put(s.team(), s));
        return last;
    }

    /** What answers may call itself anything. */
    private static boolean same(String one, String other) {
        try {
            return Instance.same(one, other);
        } catch (AddressException e) {
            return false;
        }
    }

    static String day(LocalDate day) {
        return DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK).format(day);
    }

    static String and(List<String> names) {
        return names.size() < 2 ? String.join("", names)
                : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
    }
}
