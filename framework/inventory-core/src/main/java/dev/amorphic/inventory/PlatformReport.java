package dev.amorphic.inventory;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectReader;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What one platform says is there, at one moment (spec 10, section 8). Docker, Kubernetes and the rest each have a reader
 * of their own, and every reader writes this form, so nothing else has to know which platform it was.
 *
 * <p>It is only what the platform says. Who a running thing really is, it says itself, and {@link Whereabouts} compares
 * the two. Anything that can't be told is left out. That isn't the same as nothing: Docker holds no memory for what it
 * runs, so its reader says that 0 is held.
 *
 * <p>A report with anything else in it is refused. A platform knows things that nobody should pass on, such as the
 * passwords a program was started with, and a part nobody agreed to might be one of them.
 *
 * @param platform which platform, such as {@code docker}
 * @param at       when it was asked
 * @param covers   the place that this is about: a computer, or a cluster. Of what is inside it, everything of the kinds in
 *                 {@code sees} is here
 * @param identity the platform's own name for that place, which nobody chose. It shows if two places were given one name
 * @param has      how much room that place has in all, by what is shared out
 * @param sees     the kinds of place that this reader would have found, such as {@code place.docker.network}. One that is
 *                 specified and isn't here, isn't there. Of any other kind, nothing can be said
 * @param places   the places that were found, besides {@code covers} itself
 * @param found    what runs, or has stopped and is still kept
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PlatformReport(String schema, String platform, Instant at, String covers, String identity,
        Map<String, Double> has, List<String> sees, List<Place> places, List<Found> found) {

    public static final String SCHEMA = "pkg:schema/platform-report@1.0";

    /** The names of the two amounts that every platform which runs programs can speak of. */
    public static final String MEMORY = "memory";
    public static final String PROCESSORS = "processors";

    private static final ObjectReader STRICT = Json.MAPPER.readerFor(PlatformReport.class)
            .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    /**
     * A place, and how much room it has: {@code memory} in bytes, {@code processors}, or whatever else the platform shares
     * out. Empty if it has no room of its own, as a network hasn't.
     */
    public record Place(String address, Map<String, Double> has) {
        public Place {
            needed(address, "a place's address");
            address = written(address);
            has = kept(has);
        }
    }

    /**
     * One thing that the platform runs.
     *
     * @param name     what the platform calls it
     * @param id       the platform's own identity for it, which a replacement doesn't share
     * @param instance which instance it was labelled as, {@code pkg:instance/<name>}, or null if it has no label. This is a
     *                 claim, and not evidence
     * @param image    what it was made from
     * @param places   every place it is in, besides the one the report covers. It may be in several
     * @param running  whether it runs now. One that has stopped is still there, and can be started again
     * @param amounts  what it takes, by what is shared out: {@code memory} in bytes, {@code processors}
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Found(String name, String id, String instance, Image image, List<String> places, boolean running,
            Map<String, Amounts> amounts) {
        public Found {
            needed(name, "the name of something found");
            needed(id, "the identity of " + name);
            places = places == null ? List.of() : places.stream().map(PlatformReport::written).toList();
            amounts = amounts == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(amounts));
        }
    }

    /**
     * What something was made from.
     *
     * @param fingerprints the same for the same content, always. A platform may keep two for one image, of what it holds and
     *                     of what it fetched, and then both are here
     * @param named        only what somebody called it, which may be given to another image tomorrow
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Image(List<String> fingerprints, String named) {
        public Image {
            fingerprints = fingerprints == null ? List.of() : fingerprints.stream().distinct().sorted().toList();
            needed(fingerprints.isEmpty() ? null : fingerprints.getFirst(), "an image's fingerprint");
        }
    }

    /**
     * Three of the four amounts (spec 10, section 7); the fourth, what is needed, is for the recipe to say. Each is null if
     * the platform can't tell.
     *
     * @param held    what is set aside for it, used or not
     * @param allowed the most it may take
     * @param noLimit true if it may take whatever there is; then {@code allowed} is null
     * @param used    what it takes now
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Amounts(Double held, Double allowed, @JsonProperty("no-limit") Boolean noLimit, Double used) {
        public Amounts {
            if (allowed != null && Boolean.TRUE.equals(noLimit)) {
                throw new IllegalArgumentException("something is allowed " + allowed + ", and also has no limit");
            }
            for (Double amount : new Double[] {held, allowed, used}) {
                if (amount != null && !(amount >= 0)) {
                    throw new IllegalArgumentException("an amount can't be " + amount);
                }
            }
        }

        Amounts withoutUse() {
            return new Amounts(held, allowed, noLimit, null);
        }
    }

    public PlatformReport {
        if (!SCHEMA.equals(schema)) {
            throw new IllegalArgumentException("a platform's report follows " + SCHEMA + ", not " + schema);
        }
        needed(platform, "the platform");
        needed(covers, "the place it covers");
        needed(identity, "the platform's own identity for " + covers);
        if (at == null) {
            throw new IllegalArgumentException("a platform's report needs the time it was made");
        }
        covers = written(covers);
        has = kept(has);
        sees = sees == null ? List.of() : List.copyOf(sees);
        places = places == null ? List.of() : List.copyOf(places);
        found = found == null ? List.of() : List.copyOf(found);
        if (found.stream().map(Found::id).distinct().count() != found.size()) {
            throw new IllegalArgumentException("a platform's report has two things with one identity");
        }
    }

    /** Reads a report. One that has something in it that this form doesn't, is refused. */
    public static PlatformReport read(String json) {
        try {
            PlatformReport report = STRICT.readValue(json);
            if (report == null) {
                throw new IllegalArgumentException("there is no report here");
            }
            return report;
        } catch (JsonProcessingException e) {
            // Only what is wrong, and never what was there: it may be just what shouldn't have been passed on.
            Throwable cause = e.getCause();
            throw new IllegalArgumentException(e instanceof com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException u
                    ? "it has a part called '" + u.getPropertyName() + "', which isn't in " + SCHEMA
                    : cause instanceof IllegalArgumentException ? cause.getMessage() : "it isn't JSON of the form " + SCHEMA);
        }
    }

    public String json() {
        try {
            return Json.MAPPER.writeValueAsString(this);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Whether {@code other} is about the same place, as the platform itself knows it. */
    boolean continues(PlatformReport other) {
        return about().equals(other.about()) && identity.equals(other.identity());
    }

    /** Which platform, and the place as people know it. */
    String about() {
        return platform + " on " + covers;
    }

    /** This without what changes all the time: what is kept in the record. */
    PlatformReport lasting() {
        return new PlatformReport(schema, platform, at, covers, identity, has, sees.stream().sorted().toList(),
                places.stream().sorted(java.util.Comparator.comparing(Place::address)).toList(),
                found.stream().map(f -> {
                    Map<String, Amounts> kept = new LinkedHashMap<>();
                    f.amounts().forEach((what, a) -> kept.put(what, a.withoutUse()));
                    return new Found(f.name(), f.id(), f.instance(), f.image(), f.places().stream().sorted().toList(),
                            f.running(), kept);
                }).sorted(java.util.Comparator.comparing(Found::id)).toList());
    }

    PlatformReport asOf(Instant when) {
        return new PlatformReport(schema, platform, when, covers, identity, has, sees, places, found);
    }

    /** An address the one way it is written, whatever order its parts came in. One that can't be read is left as it is. */
    private static String written(String address) {
        try {
            return Address.parse(address).toString();
        } catch (AddressException e) {
            return address;
        }
    }

    private static Map<String, Double> kept(Map<String, Double> amounts) {
        return amounts == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(amounts));
    }

    private static void needed(String text, String what) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("a platform's report needs " + what);
        }
    }
}
