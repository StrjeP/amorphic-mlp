package dev.amorphic.docker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Decisions;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.inventory.PlatformReport;
import dev.amorphic.inventory.PlatformReport.Amounts;
import dev.amorphic.inventory.PlatformReport.Found;
import dev.amorphic.inventory.PlatformReport.Image;
import dev.amorphic.inventory.PlatformReport.Place;
import dev.amorphic.lens.Detail;
import dev.amorphic.lens.Item;
import dev.amorphic.lens.Lens;
import dev.amorphic.lens.Lenses;
import dev.amorphic.lens.View;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Docker's reader: what Docker says of one computer, seen through two lenses, in the form that every platform's reader
 * writes (spec 10, section 8).
 *
 * <p>Everything Docker says is put into {@link Item}s, and a report is made only from what comes back through the lenses.
 * Both have to be agreed first, by whoever owns the readers and by whoever runs the computer.
 */
final class Reader {

    static final String PLATFORM = "docker";
    /** What a Docker network is, in the catalogue. */
    static final String NETWORK = "place.docker.network";
    static final String VIEWER = "pkg:amorphic/inventory";
    static final String PURPOSE = "find-where-things-run";
    /** Docker lists these two as networks, but they mean that a container has none, or uses the computer's own. */
    private static final Set<String> NOT_NETWORKS = Set.of("none", "host");
    private static final ObjectMapper JSON = new ObjectMapper();

    /** Nothing may be shown, or what is shown isn't enough to make a report of. */
    static final class NotSeen extends RuntimeException {
        NotSeen(String why) {
            super(why);
        }
    }

    private final Address computer;
    private final Item.Group containers;
    private final Lens forComputer = lens("docker-computer");
    private final Lens forContainers = lens("docker-container");
    private final Lenses lenses;
    private final Clock clock;
    /** What Docker said, while a report is being made of it. */
    private Map<Address, Item> items = Map.of();

    /**
     * @param computer  what this computer is called, by whoever runs it. Docker's own name for it won't do: it may be the
     *                  same on every computer
     * @param decisions who has agreed to the lenses
     * @param looks     the file that each look is recorded in
     */
    Reader(String computer, Decisions decisions, Path looks, Clock clock) {
        if (computer == null || !computer.matches("[A-Za-z0-9][A-Za-z0-9_.-]*")) {
            throw new IllegalArgumentException("a computer's name is made of letters, digits, '-', '_' and '.', not '" + computer + "'");
        }
        this.computer = Address.parse("pkg:place.computer/" + computer);
        this.containers = containersOf(computer);
        this.clock = clock;
        this.lenses = new Lenses(List.of(forComputer, forContainers), a -> Optional.ofNullable(items.get(a)), decisions, looks, clock);
    }

    static Item.Group containersOf(String computer) {
        return new Item.Group(Address.parse("pkg:docker.container/*?computer=" + computer), "whoever runs " + computer);
    }

    /** Whoever runs this computer, as one of the two who have to agree. */
    String speaker() {
        return containers.speaker();
    }

    /** Whoever owns the lenses, as the other. */
    String owner() {
        return forComputer.owner();
    }

    /** What came of agreeing to each lens, by the lens. */
    synchronized Map<Lens, Approvals.Answer> agree(String by, String as) {
        Map<Lens, Approvals.Answer> answers = new LinkedHashMap<>();
        answers.put(forComputer, lenses.agreeForAll(forComputer.address(), justThis(), Proof.computer(), by, as));
        answers.put(forContainers, lenses.agreeForAll(forContainers.address(), containers, Proof.container(), by, as));
        return answers;
    }

    /** Takes back what {@code as} agreed to. From then on, nothing is reported. */
    synchronized Map<Lens, Approvals.Answer> takeBack(String by, String as, String why) {
        Map<Lens, Approvals.Answer> answers = new LinkedHashMap<>();
        answers.put(forComputer, lenses.takeBackForAll(forComputer.address(), justThis(), by, as, why));
        answers.put(forContainers, lenses.takeBackForAll(forContainers.address(), containers, by, as, why));
        return answers;
    }

    /** The computer, which may be agreed for before anybody has asked Docker anything. */
    private Item.Group justThis() {
        return new Item.Group(computer, speaker());
    }

    /** What the lenses show of {@code said}, as a report. */
    synchronized PlatformReport report(Docker.Answers said) {
        Instant at = clock.instant();
        Map<Address, Item> all = new LinkedHashMap<>();
        all.put(computer, new Item(computer, aspects("computer", Sorted.computer(said.computer(), said.networks()), at), justThis()));
        List<Address> each = new ArrayList<>();
        said.containers().forEach(c -> {
            Item one = container(c, said, containers, at);
            all.put(one.address(), one);
            each.add(one.address());
        });
        items = all;
        try {
            Shown room = new Shown("this computer", lenses.look(VIEWER, computer, PURPOSE), "computer");
            List<Shown> seen = new ArrayList<>();
            lenses.lookAtEach(VIEWER, containers, each, PURPOSE)
                    .forEach((address, view) -> seen.add(new Shown("a container", view, "container")));
            return report(room, seen, at);
        } finally {
            items = Map.of();
        }
    }

    static Item container(JsonNode said, Docker.Answers all, Item.Group group, Instant at) {
        String id = said.path("Id").asText();
        JsonNode image = all.images().stream().filter(i -> i.path("Id").equals(said.path("Image"))).findFirst().orElse(null);
        JsonNode use = all.uses().stream().filter(u -> u.path("ID").asText().equals(id)).findFirst().orElse(null);
        return new Item(Address.parse(group.address().toString().replace("*", id)),
                aspects("container", Sorted.container(said, image, use), at), group);
    }

    /** What was said, and that the inventory is one of those it may be shown to. */
    static Map<String, Item.Recorded> aspects(String name, ObjectNode sorted, Instant at) {
        ObjectNode inventory = JSON.createObjectNode().put("who", VIEWER).put("is", "inventory");
        return Map.of(name, new Item.Recorded(new Aspect(Address.parse("pkg:schema/docker-" + name + "-sorted@1.0"), sorted), at),
                Item.RELATIONSHIPS, new Item.Recorded(new Aspect(Address.parse("pkg:schema/relationships@1.0"),
                        JSON.createArrayNode().add(inventory)), at));
    }

    private PlatformReport report(Shown room, List<Shown> seen, Instant at) {
        Map<String, Double> has = new LinkedHashMap<>();
        has.put(PlatformReport.MEMORY, room.number("memory"));
        has.put(PlatformReport.PROCESSORS, room.number("processors"));
        return new PlatformReport(PlatformReport.SCHEMA, PLATFORM, at, computer.toString(), room.text("identity"), has,
                List.of(NETWORK), networks(room).stream().map(n -> new Place(n, null)).toList(),
                seen.stream().map(this::found).toList());
    }

    private Found found(Shown one) {
        List<String> fingerprints = new ArrayList<>(List.of(one.text("image")));
        fingerprints.addAll(one.all("image-fetched-as"));
        Map<String, Amounts> amounts = new LinkedHashMap<>();
        amounts.put(PlatformReport.MEMORY, amounts(one.number("memory-allowed"), Measured.bytes(one.text("memory-used"))));
        amounts.put(PlatformReport.PROCESSORS, amounts(Measured.processors(one.number("processors-allowed"),
                one.number("processor-time"), one.number("processor-period"), one.text("processors-named")),
                Measured.share(one.text("processors-used"))));
        return new Found(one.text("name"), one.text("id"), one.text("instance"),
                new Image(fingerprints, one.text("image-named")), networks(one), one.yes("running"), amounts);
    }

    /**
     * Docker sets nothing aside for a container, so 0 is held, whatever it is allowed.
     *
     * @param allowed the most it may take, 0 for no limit, or null if Docker didn't say
     */
    private static Amounts amounts(Double allowed, Double used) {
        boolean none = allowed != null && allowed == 0;
        return new Amounts(0.0, none ? null : allowed, none ? true : null, used);
    }

    private List<String> networks(Shown of) {
        return of.all("networks").stream().filter(n -> !NOT_NETWORKS.contains(n))
                .map(n -> "pkg:" + NETWORK + "/" + n + "?computer=" + computer.name()).toList();
    }

    /** One thing as the lens shows it. */
    private static final class Shown {
        private final Map<String, Detail> details;

        Shown(String what, View view, String aspect) {
            switch (view) {
                case View.Nothing n -> throw new NotSeen("nothing about " + what + " can be shown: " + n.why());
                case View.Through t -> {
                    if (!t.enough()) {
                        throw new NotSeen("Docker's answer about " + what + " has no " + t.missing().stream()
                                .map(m -> m.substring(m.indexOf('.') + 1)).collect(Collectors.joining(" or "))
                                + ", so this version of Docker may be one that this reader doesn't know");
                    }
                    details = t.aspects().get(aspect).details();
                }
            }
        }

        private Optional<JsonNode> value(String name) {
            return details.get(name) instanceof Detail.Shown s ? Optional.of(s.value()) : Optional.empty();
        }

        String text(String name) {
            return value(name).map(JsonNode::asText).filter(t -> !t.isBlank()).orElse(null);
        }

        Double number(String name) {
            return value(name).filter(JsonNode::isNumber).map(JsonNode::asDouble).orElse(null);
        }

        boolean yes(String name) {
            return value(name).map(JsonNode::asBoolean).orElse(false);
        }

        List<String> all(String name) {
            List<String> all = new ArrayList<>();
            value(name).ifPresent(v -> v.forEach(one -> all.add(one.asText())));
            return all;
        }
    }

    /** One of the two lenses, as it is written. */
    static String page(String name) {
        try (InputStream in = Reader.class.getResourceAsStream(name + ".yaml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Lens lens(String name) {
        return Lens.parse(page(name));
    }
}
