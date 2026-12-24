package dev.amorphic.lens;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Decisions;
import dev.amorphic.envelope.Aspect;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Ana, who is invented, the lenses over her, and the evidence for each. */
final class Ana {

    static final ObjectMapper YAML = new YAMLMapper();
    static final Address ANA = Address.parse("pkg:person/ana");
    static final Clock NOON = Clock.fixed(Instant.parse("2026-12-24T12:00:00Z"), ZoneOffset.UTC);
    static final LocalDate TODAY = LocalDate.of(2026, 12, 24);
    static final List<String> LENSES = List.of("ward-patient", "wake-check", "give-medicine", "family", "adviser", "repair");

    private Ana() {}

    static String text(String name) {
        try (InputStream in = Ana.class.getResourceAsStream("/ana/" + name + ".yaml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static JsonNode json(String yaml) {
        try {
            return YAML.readTree(yaml);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Lens lens(String name) {
        return Lens.parse(text(name));
    }

    static Item ana() {
        JsonNode written = json(text("ana"));
        Map<String, Item.Recorded> aspects = new LinkedHashMap<>();
        written.path("aspects").properties().forEach(a -> aspects.put(a.getKey(), new Item.Recorded(
                new Aspect(Address.parse("pkg:schema/person-" + a.getKey() + "@1.0"), a.getValue().path("body")),
                Instant.parse(a.getValue().path("at").asText()))));
        return new Item(Address.parse(written.path("address").asText()), written.path("speaker").asText(), aspects);
    }

    /** Ana with one aspect recorded differently, or not at all. */
    static Item with(String aspect, String body) {
        Item ana = ana();
        Map<String, Item.Recorded> aspects = new LinkedHashMap<>(ana.aspects());
        Item.Recorded was = aspects.remove(aspect);
        if (body != null) {
            aspects.put(aspect, new Item.Recorded(new Aspect(was.aspect().schema(), json(body)), was.at()));
        }
        return new Item(ana.address(), ana.speaker(), aspects);
    }

    static Evidence evidence(List<Evidence.Example> examples, Evidence.Pair... pairs) {
        return new Evidence(TODAY, examples, List.of(pairs));
    }

    static Evidence.Pair pair(String place, String instead) {
        return new Evidence.Pair(ana(), place, TextNode.valueOf(instead));
    }

    static Evidence.Example sees(String... detailsAndValues) {
        Map<String, JsonNode> expected = new LinkedHashMap<>();
        for (int i = 0; i < detailsAndValues.length; i += 2) {
            expected.put(detailsAndValues[i], json(detailsAndValues[i + 1]));
        }
        return new Evidence.Example(ana(), expected);
    }

    static Evidence evidenceFor(String lens) {
        Evidence.Pair family = pair("name.family", "Silva");
        Evidence.Pair birthday = pair("birth.date", "1992-03-15");
        Evidence.Pair birthplace = pair("birth.place", "Leeds");
        return switch (lens) {
            case "ward-patient" -> evidence(List.of(sees("patient.age", "34", "patient.blood-group", "O",
                    "patient.rhesus-factor", "negative", "allergies.allergic-to", "[penicillin]")), birthday, birthplace,
                    pair("finances.savings", "none"));
            case "wake-check" -> evidence(List.of(sees("patient.call-them", "Ana")), family);
            case "give-medicine" -> evidence(List.of(sees("patient.call-them", "Ana", "patient.allergic-to", "[penicillin]")),
                    family);
            case "family" -> evidence(List.of(sees("person.called", "Ana")), family, pair("birth.date", "1950-01-01"));
            case "adviser" -> evidence(List.of(sees("client.savings", "8200", "client.owes", "0")), birthday, birthplace);
            case "repair" -> evidence(List.of(sees("car.registration", "AB12 CDE")));
            default -> throw new IllegalArgumentException(lens);
        };
    }

    /** Every lens over {@code item}, with nobody having agreed to any yet. */
    static Lenses lenses(Item item, Decisions decisions, Path looks) {
        return new Lenses(LENSES.stream().map(Ana::lens).toList(),
                a -> a.equals(item.address()) ? Optional.of(item) : Optional.empty(), decisions, looks, NOON);
    }

    /** The lens's owner and Ana both agree to it. */
    static List<Approvals.Answer> agree(Lenses lenses, String name) {
        Lens lens = lens(name);
        List<Approvals.Answer> answers = new ArrayList<>();
        answers.add(lenses.agree(lens.address(), ANA, evidenceFor(name), "Priya", lens.owner()));
        answers.add(lenses.agree(lens.address(), ANA, evidenceFor(name), "Ana", "Ana"));
        return answers;
    }

    static Lenses agreed(Item item, Path looks) {
        Lenses lenses = lenses(item, Decisions.inMemory(), looks);
        LENSES.forEach(name -> agree(lenses, name));
        return lenses;
    }

    /** What is seen, as a page can show it. */
    static String said(View view) {
        return switch (view) {
            case View.Nothing n -> "nothing: " + n.why();
            case View.Through t -> {
                List<String> details = new ArrayList<>();
                t.aspects().values().forEach(a -> a.details().forEach((name, d) -> details.add(name + " " + switch (d) {
                    case Detail.Shown s -> value(s.value());
                    case Detail.NotShown n -> n.why();
                })));
                yield String.join(", ", details);
            }
        };
    }

    private static String value(JsonNode value) {
        if (!value.isArray()) {
            return value.asText();
        }
        List<String> all = new ArrayList<>();
        value.forEach(v -> all.add(v.asText()));
        return all.isEmpty() ? "none" : String.join(" and ", all);
    }
}
