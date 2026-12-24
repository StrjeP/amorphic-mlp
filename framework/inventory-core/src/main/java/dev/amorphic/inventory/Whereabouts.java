package dev.amorphic.inventory;

import com.fasterxml.jackson.annotation.JsonInclude;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.Places;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Where each thing is, what it was made from and what it takes (spec 10, section 8): what the platforms say
 * ({@link PlatformReport}), joined to the instances that were declared and the places in the catalogue.
 *
 * <p>It says what it doesn't know. Once a report is too old, nothing in it is taken for the present. And a place that no
 * platform's reader would have found isn't said to be missing.
 *
 * @param looks    each place a platform reported on, and when
 * @param things   everything that is there, or was, as last known
 * @param places   every place that was found or is specified
 * @param problems what is there and nobody told us about, what should be there and isn't, and where a platform and the
 *                 services disagree. Reported, and not acted on
 */
public record Whereabouts(List<Look> looks, List<Thing> things, List<Spot> places, List<String> problems) {

    /** How old a report may be and still be taken for the present, for whoever has no reason to choose otherwise. */
    public static final Duration FRESH = Duration.ofMinutes(10);

    public enum State {
        /** The platform says so, in a report that is recent enough. */
        THERE,
        /**
         * A report that would have it hasn't. For a place that is a recent one, since a place can come back. Something that
         * ran can't: whatever replaces it has an identity of its own.
         */
        NOT_THERE,
        /** No recent report would say. */
        NOT_KNOWN
    }

    /** @param old whether it is too old to say where anything is now */
    public record Look(String platform, String covers, Instant at, boolean old) {}

    /**
     * One thing that a platform runs, or ran.
     *
     * @param instance the instance it was labelled as, or null if it has no label that can be read
     * @param answersAs who really answers at that instance's web address, if it is somebody else; null otherwise. A service
     *                 knows who it is, and a label is only what somebody wrote on it, so the service counts
     * @param version  what that instance is one of, as it was declared; null if it wasn't declared
     * @param asOf     when that was so: the time of the report that shows it. For something that is gone, the first report
     *                 without it
     * @param running  whether it ran when it was last seen there
     * @param places   every place it is in, or was last: those the platform named, the one the report is about, and every
     *                 place that those are inside
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Thing(String platform, String name, String id, String instance, String answersAs, String version, State state, Instant asOf,
            boolean running, PlatformReport.Image image, List<String> places, Map<String, PlatformReport.Amounts> amounts) {
        public Thing {
            places = places == null ? List.of() : List.copyOf(places);
            amounts = amounts == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(amounts));
        }

        /** Which instance it is, as far as anybody can tell; null if nothing says. */
        public String who() {
            return answersAs == null ? instance : answersAs;
        }
    }

    /**
     * One place.
     *
     * @param specified whether it is in the catalogue
     * @param asOf      as for a {@link Thing}; null if no platform has ever said anything of it
     * @param has       how much room it has, as the platform said
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Spot(String address, State state, boolean specified, Instant asOf, Map<String, Double> has) {
        public Spot {
            has = has == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(has));
        }
    }

    public Whereabouts {
        looks = List.copyOf(looks);
        things = List.copyOf(things);
        places = List.copyOf(places);
        problems = List.copyOf(problems);
    }

    /** Where {@code instance} is. More than one if several say they are it, or if it was elsewhere and nobody has looked since. */
    public List<Thing> of(Address instance) {
        return things.stream().filter(t -> t.state() != State.NOT_THERE && instance.toString().equals(t.who())).toList();
    }

    /** Everything that is in {@code place}, or may still be: what would stop if it closed. */
    public List<Thing> in(Address place) {
        return things.stream().filter(t -> t.state() != State.NOT_THERE && t.places().contains(place.toString())).toList();
    }

    /** Everything made from the image with this fingerprint that is there, or may still be. */
    public List<Thing> madeFrom(String fingerprint) {
        return things.stream().filter(t -> t.state() != State.NOT_THERE && t.image() != null
                && t.image().fingerprints().contains(fingerprint)).toList();
    }

    /** What is known besides what the platforms say. */
    record Known(Places places, Instances declared, boolean acceptUndeclared, List<InventorySnapshot.Standing> standings) {}

    /**
     * @param reports the reports of each platform's reader, for one place each, oldest first: those that were kept, and then
     *                the latest
     */
    static Whereabouts join(List<List<PlatformReport>> reports, Known known, Instant now, Duration fresh) {
        Joining j = new Joining(known);
        for (List<PlatformReport> one : reports) {
            j.add(one, one.getLast().at().plus(fresh).isBefore(now));
        }
        return j.finish();
    }

    /** Puts them together, one platform's reader at a time. */
    private static final class Joining {
        final Known known;
        final List<Look> looks = new ArrayList<>();
        final List<Thing> things = new ArrayList<>();
        final Map<String, Spot> spots = new LinkedHashMap<>();
        final Set<String> problems = new LinkedHashSet<>();
        /** Those with a label that can't be read, which is already said. */
        final Set<String> misread = new LinkedHashSet<>();
        /** The recent reports, by what they are about. */
        final Map<String, PlatformReport> recent = new LinkedHashMap<>();

        Joining(Known known) {
            this.known = known;
        }

        void add(List<PlatformReport> reports, boolean old) {
            PlatformReport last = reports.getLast();
            if (unusable(last, known.places()).isPresent()) {
                // Kept from when the catalogue described this kind of place. A new report like it is refused, with the reason.
                return;
            }
            looks.add(new Look(last.platform(), last.covers(), last.at(), old));
            if (!old) {
                PlatformReport other = recent.putIfAbsent(last.about(), last);
                if (other != null) {
                    problems.add("two places are both called " + last.covers() + ": " + last.platform() + " knows one as "
                            + other.identity() + " and one as " + last.identity());
                }
            }
            State state = old ? State.NOT_KNOWN : State.THERE;
            Map<String, Thing> seen = new LinkedHashMap<>();
            Map<String, Spot> found = new LinkedHashMap<>();
            for (PlatformReport r : reports) {
                boolean latest = r == last;
                Set<String> ids = new LinkedHashSet<>();
                r.found().forEach(f -> {
                    ids.add(f.id());
                    seen.put(f.id(), thing(r, f, state, latest && !old));
                });
                seen.replaceAll((id, t) -> ids.contains(id) || t.state() == State.NOT_THERE ? t : gone(t, r.at()));
                Set<String> there = new LinkedHashSet<>();
                there.add(r.covers());
                found.put(r.covers(), new Spot(r.covers(), state, false, r.at(), r.has()));
                r.places().forEach(p -> place(r, p.address(), latest && !old).map(Address::toString).ifPresent(a -> {
                    there.add(a);
                    found.put(a, new Spot(a, state, false, r.at(), p.has()));
                }));
                // A reader that doesn't look for that kind of place says nothing by leaving it out.
                found.replaceAll((a, s) -> there.contains(a) || s.state() == State.NOT_THERE ? s : new Spot(a,
                        old || !r.sees().contains(Address.parse(a).kind()) ? State.NOT_KNOWN : State.NOT_THERE, false,
                        r.at(), s.has()));
            }
            things.addAll(seen.values());
            found.forEach((address, s) -> spots.merge(address, s, Joining::surer));
        }

        /** Of what two readers say about one place, the one that knows more: that it is there, and then that it isn't. */
        static Spot surer(Spot one, Spot other) {
            return other.state().compareTo(one.state()) < 0 ? other : one;
        }

        static Thing gone(Thing t, Instant at) {
            return new Thing(t.platform(), t.name(), t.id(), t.instance(), null, t.version(), State.NOT_THERE, at, t.running(), t.image(),
                    t.places(), t.amounts());
        }

        Thing thing(PlatformReport r, PlatformReport.Found f, State state, boolean say) {
            Address instance = null;
            if (f.instance() != null) {
                try {
                    instance = Instance.name(f.instance());
                } catch (AddressException e) {
                    if (say) {
                        problems.add(f.name() + ", which " + r.about() + " runs, is labelled '" + f.instance()
                                + "', which isn't the address of an instance");
                        misread.add(f.id());
                    }
                }
            }
            String label = instance == null ? null : instance.toString();
            Optional<Instances.Declared> declared = label == null ? Optional.empty() : known.declared().identity(label);
            Set<String> places = new LinkedHashSet<>();
            for (String p : f.places()) {
                place(r, p, say).ifPresent(a -> {
                    places.add(a.toString());
                    known.places().around(a).forEach(outer -> places.add(outer.toString()));
                });
            }
            Address covers = Address.parse(r.covers());
            places.add(covers.toString());
            known.places().around(covers).forEach(outer -> places.add(outer.toString()));
            return new Thing(r.platform(), f.name(), f.id(), label, null, declared.map(d -> d.realises().toString()).orElse(null),
                    state, r.at(), f.running(), f.image(), List.copyOf(places), f.amounts());
        }

        /** The place at {@code address}, if that is how its kind is written. */
        Optional<Address> place(PlatformReport r, String address, boolean say) {
            try {
                Address a = Address.parse(address);
                known.places().check(a);
                return Optional.of(a);
            } catch (IllegalArgumentException e) {
                if (say) {
                    problems.add(r.about() + " names a place that can't be read: " + e.getMessage());
                }
                return Optional.empty();
            }
        }

        Whereabouts finish() {
            disagreements();
            // One that was replaced, or has moved, isn't gone: its instance is there, as something else.
            Set<String> present = new LinkedHashSet<>();
            things.stream().filter(t -> t.state() == State.THERE && t.who() != null).forEach(t -> present.add(t.who()));
            things.removeIf(t -> t.state() == State.NOT_THERE && t.instance() != null && present.contains(t.instance()));

            Map<String, Spot> all = new LinkedHashMap<>();
            for (Entry e : known.places().specified()) {
                all.put(e.address().toString(), specified(e.address(), spots.get(e.address().toString())));
            }
            spots.forEach(all::putIfAbsent);
            all.values().forEach(s -> {
                if (s.specified() && s.state() == State.NOT_THERE) {
                    problems.add(s.address() + " should be there, and isn't");
                } else if (!s.specified() && s.state() == State.THERE && !known.acceptUndeclared()) {
                    problems.add(s.address() + " is there, and isn't in the catalogue");
                }
            });
            strangers();
            twice();
            return new Whereabouts(looks, things, List.copyOf(all.values()), List.copyOf(problems));
        }

        /** A specified place: as it was found, or missing if a recent report would have it, or otherwise not known. */
        Spot specified(Address place, Spot found) {
            String address = place.toString();
            if (found != null && found.state() != State.NOT_KNOWN) {
                return new Spot(address, found.state(), true, found.asOf(), found.has());
            }
            Set<Address> around = known.places().around(place);
            return recent.values().stream()
                    .filter(r -> r.sees().contains(place.kind()) && around.contains(Address.parse(r.covers())))
                    .findFirst().map(r -> new Spot(address, State.NOT_THERE, true, r.at(), null))
                    .orElse(found == null ? new Spot(address, State.NOT_KNOWN, true, null, null)
                            : new Spot(address, State.NOT_KNOWN, true, found.asOf(), found.has()));
        }

        /** What is there and nobody told us about. */
        void strangers() {
            if (known.acceptUndeclared()) {
                return;
            }
            for (Thing t : things) {
                if (t.state() == State.THERE && t.version() == null && !misread.contains(t.id())) {
                    problems.add(t.name() + ", which " + t.platform() + " runs, " + (t.who() == null
                            ? "doesn't say which instance it is" : "says that it is " + t.who() + ", which nobody declared"));
                }
            }
        }

        /** Two that run and say that they are one instance. */
        void twice() {
            Map<String, List<String>> running = new LinkedHashMap<>();
            things.stream().filter(t -> t.state() == State.THERE && t.running() && t.who() != null)
                    .forEach(t -> running.computeIfAbsent(t.who(), i -> new ArrayList<>()).add(t.name()));
            running.forEach((instance, names) -> {
                if (names.size() > 1) {
                    problems.add(String.join(" and ", names.stream().sorted().toList()) + " all say that they are " + instance);
                }
            });
        }

        /**
         * A label says which instance runs, and the service says who it is. Where another answers at that instance's web
         * address, the service is believed. If the other is known to run too, they only share the address.
         */
        void disagreements() {
            Set<String> running = new LinkedHashSet<>();
            things.stream().filter(t -> t.state() == State.THERE && t.running() && t.instance() != null)
                    .forEach(t -> running.add(t.instance()));
            things.replaceAll(t -> {
                if (t.state() != State.THERE || !t.running() || t.version() == null) {
                    return t;
                }
                String url = known.declared().identity(t.instance()).orElseThrow().handle();
                Optional<String> other = known.standings().stream()
                        .filter(s -> url != null && s.answers() && s.where().equals(Http.base(url)))
                        .flatMap(s -> named(s.instance()).stream())
                        .filter(who -> !running.contains(who)).findFirst();
                if (other.isEmpty()) {
                    return t;
                }
                String who = other.get();
                problems.add(t.platform() + " runs " + t.name() + " as " + t.instance() + ", but what answers at "
                        + Http.base(url) + " says that it is " + who);
                return new Thing(t.platform(), t.name(), t.id(), t.instance(), who,
                        known.declared().identity(who).map(d -> d.realises().toString()).orElse(null), t.state(), t.asOf(),
                        t.running(), t.image(), t.places(), t.amounts());
            });
        }

        /** The address of the instance that a service said it is, if that can be read as one. */
        private static Optional<String> named(String said) {
            try {
                return said == null || said.isBlank() ? Optional.empty() : Optional.of(Instance.name(said).toString());
            } catch (AddressException e) {
                return Optional.empty();
            }
        }
    }

    /** Why nothing in {@code report} can be used, if so: the place it is about isn't one that the catalogue describes. */
    static Optional<String> unusable(PlatformReport report, Places places) {
        try {
            places.check(Address.parse(report.covers()));
            return Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.of(e.getMessage());
        }
    }
}
