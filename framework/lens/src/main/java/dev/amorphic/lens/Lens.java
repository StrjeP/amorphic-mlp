package dev.amorphic.lens;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import dev.amorphic.addressing.Address;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * How one kind of item is seen, by those with one relationship to it, for one purpose (spec 08, section 4). It is read
 * from a page of rules that a person can read too, and one that isn't honest about what it leaves out is refused.
 */
public final class Lens {

    private static final ObjectMapper YAML = YAMLMapper.builder(YAMLFactory.builder().build())
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private record Written(String entry, About about, Owner owner, @JsonProperty("for") For whom, List<String> reads,
            LinkedHashMap<String, Shows> shows, @JsonProperty("leaves-out") LinkedHashMap<String, String> leavesOut) {}

    private record About(String description) {}

    private record Owner(String name) {}

    private record For(String relationship, String purpose) {}

    private record Shows(String schema, LinkedHashMap<String, Map<String, String>> details, List<String> needs) {}

    /** One aspect of the result: its form, how each detail is worked out, and which of them the purpose needs. */
    record Part(Address schema, Map<String, Rule> details, List<String> needs) {}

    private final Address address;
    private final String description;
    private final String owner;
    private final String relationship;
    private final String purpose;
    private final List<String> reads;
    private final Map<String, Part> shows = new LinkedHashMap<>();
    private final Map<Path, String> leavesOut = new LinkedHashMap<>();
    private final String fingerprint;

    private Lens(Written w, String text) {
        address = Address.parse(w.entry());
        if (!address.kind().equals("lens") || address.version().isEmpty()) {
            throw new IllegalArgumentException("a lens is called pkg:lens/<name>@<version>, not " + address);
        }
        description = said(w.about() == null ? null : w.about().description(), "a description");
        owner = said(w.owner() == null ? null : w.owner().name(), "an owner");
        relationship = said(w.whom() == null ? null : w.whom().relationship(), "a relationship it is for");
        purpose = said(w.whom() == null ? null : w.whom().purpose(), "a purpose it is for");
        reads = w.reads() == null ? List.of() : List.copyOf(w.reads());
        if (w.shows() == null || w.shows().isEmpty()) {
            throw new IllegalArgumentException(address + " shows nothing");
        }
        w.shows().forEach((name, s) -> shows.put(name, part(name, s)));
        if (w.leavesOut() != null) {
            w.leavesOut().forEach((path, why) -> leavesOut.put(new Path(path), said(why, "a reason to leave out " + path)));
        }
        honest();
        fingerprint = fingerprint(text);
    }

    /** Reads a lens from its page of rules. */
    public static Lens parse(String yaml) {
        try {
            Written written = YAML.readValue(yaml, Written.class);
            if (written == null) {
                throw new IllegalArgumentException("there is no lens here");
            }
            return new Lens(written, yaml);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("this lens can't be read: " + e.getOriginalMessage(), e);
        }
    }

    private Part part(String name, Shows s) {
        if (s == null || s.schema() == null || s.details() == null || s.details().isEmpty()) {
            throw new IllegalArgumentException(address + " shows " + name + " without saying its schema and details");
        }
        Map<String, Rule> details = new LinkedHashMap<>();
        s.details().forEach((detail, rule) -> details.put(detail, Rule.parse(rule)));
        List<String> needs = s.needs() == null ? List.of() : List.copyOf(s.needs());
        for (String need : needs) {
            if (!details.containsKey(need)) {
                throw new IllegalArgumentException(address + " needs " + name + "." + need + ", but doesn't show it");
            }
        }
        return new Part(Address.parse(s.schema()), details, needs);
    }

    /** What it reads, shows and leaves out have to agree with each other. */
    private void honest() {
        for (Rule rule : rules().toList()) {
            if (!reads.contains(rule.from().aspect())) {
                throw new IllegalArgumentException(address + " uses " + rule.from() + ", but doesn't say that it reads "
                        + rule.from().aspect());
            }
            boolean said = leavesOut.keySet().stream().anyMatch(p -> p.covers(rule.from()) || rule.from().covers(p));
            if (rule instanceof Rule.Copy && said) {
                throw new IllegalArgumentException(address + " says that it leaves out " + rule.from() + ", and shows it");
            }
            if (!(rule instanceof Rule.Copy) && leavesOut.keySet().stream().noneMatch(p -> p.covers(rule.from()))
                    && rules().noneMatch(r -> r instanceof Rule.Copy && r.from().covers(rule.from()))) {
                throw new IllegalArgumentException(address + " shows only something worked out from " + rule.from()
                        + ", so it has to say that it leaves out " + rule.from());
            }
        }
        for (String aspect : reads) {
            if (rules().noneMatch(r -> r.from().aspect().equals(aspect))) {
                throw new IllegalArgumentException(address + " reads " + aspect + ", and uses nothing from it");
            }
        }
        for (Path path : leavesOut.keySet()) {
            if (!reads.contains(path.aspect())) {
                throw new IllegalArgumentException(address + " says that it leaves out " + path + ", but never reads "
                        + path.aspect());
            }
        }
    }

    Stream<Rule> rules() {
        return shows.values().stream().flatMap(p -> p.details().values().stream());
    }

    /** What {@code item} looks like through this lens, on a day. It reads, and changes nothing. */
    Map<String, View.Seen> see(Item item, LocalDate today) {
        Map<String, View.Seen> seen = new LinkedHashMap<>();
        shows.forEach((name, part) -> {
            Map<String, Detail> details = new LinkedHashMap<>();
            part.details().forEach((detail, rule) -> details.put(detail, rule.apply(item, today)));
            seen.put(name, new View.Seen(part.schema(), details));
        });
        return seen;
    }

    /** What the purpose needs and {@code seen} hasn't got, as {@code <aspect>.<detail>}. */
    List<String> missing(Map<String, View.Seen> seen) {
        List<String> missing = new ArrayList<>();
        shows.forEach((name, part) -> part.needs().forEach(need -> {
            if (seen.get(name).details().get(need) instanceof Detail.NotShown) {
                missing.add(name + "." + need);
            }
        }));
        return missing;
    }

    private String said(String text, String what) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(address + " needs " + what);
        }
        return text;
    }

    private static String fingerprint(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public Address address() {
        return address;
    }

    public String description() {
        return description;
    }

    public String owner() {
        return owner;
    }

    public String relationship() {
        return relationship;
    }

    public String purpose() {
        return purpose;
    }

    List<String> reads() {
        return reads;
    }

    Map<String, Part> shows() {
        return shows;
    }

    Map<Path, String> leavesOut() {
        return leavesOut;
    }

    /** Changes when any letter of the lens does, so an agreement can't be carried over to an edited one. */
    String fingerprint() {
        return fingerprint;
    }

    @Override
    public String toString() {
        return address.toString();
    }
}
