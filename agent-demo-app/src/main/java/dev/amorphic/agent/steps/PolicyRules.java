package dev.amorphic.agent.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.access.Handler;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * The policy step as code: the clause of {@code policy.md} that decides a request, by counting days and adding up prices. It asks
 * no model anything, so it costs nothing and says the same every time. It is sent what the prompt is sent, and gives back the same.
 * It is only as good as the facts it is given.
 *
 * <p>{@link dev.amorphic.agent.built.RefundRule} reads the same policy to check a reply, and shares no code with this on purpose:
 * a mistake in one is there for the other to catch.
 */
public final class PolicyRules {

    static final Address VERSION = Address.parse("pkg:support/policy@1.3?lang=java");

    private static final Address REPLY = Address.parse("pkg:schema/policy-clause@1.0");
    private static final int DAYS = 30;
    private static final int SALE_DAYS = 14;
    private static final BigDecimal MOST = new BigDecimal("250");

    private PolicyRules() {}

    static Map<Address, Handler> all() {
        return Map.of(VERSION, PolicyRules::answer);
    }

    private static Envelope answer(Envelope request) {
        ObjectNode body = Envelope.body();
        clause(request.primary().body()).ifPresentOrElse(c -> body.put("clause", c), () -> body.putNull("clause"));
        return Envelope.reply(request, new Aspect(REPLY, body));
    }

    /** The clause that decides {@code asked}, a policy request, or none where the policy has nothing to say about it. */
    public static OptionalInt clause(JsonNode asked) {
        JsonNode facts = asked.path("facts");
        JsonNode order = asked.path("order");
        LocalDate received = LocalDate.parse(asked.path("received").asText());
        if (!facts.path("mentions").asText("none").equals("none")) {
            return OptionalInt.of(8);
        }
        if (!order.isObject()) {
            return OptionalInt.empty();
        }
        LocalDate delivered = date(order.path("delivered"));
        LocalDate said = date(facts.path("delivered_on"));
        if (delivered != null && said != null && !said.equals(delivered)) {
            return OptionalInt.of(8); // the facts disagree with the record
        }
        String asks = facts.path("asks").asText();
        if (asks.equals("delivery-fee")) {
            // Clause 6 is about an order that has come. One still on its way falls under it once its day has passed.
            return delivered != null || received.isAfter(date(order.path("promised"))) ? OptionalInt.of(6) : OptionalInt.empty();
        }
        // Somebody whose ticket is about a refund, and who only asks for help, is asking about sending the items back.
        if (asks.equals("help") && !asked.path("category").asText().equals("refund")) {
            return OptionalInt.empty();
        }
        List<JsonNode> back = goingBack(order, facts);
        BigDecimal price = back.stream().map(i -> i.path("price").decimalValue()).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (asks.equals("money-back") && price.compareTo(MOST) > 0) {
            return OptionalInt.of(8);
        }
        if (facts.path("damaged").asBoolean()) {
            return OptionalInt.of(7);
        }
        if (delivered == null) {
            return OptionalInt.empty();
        }
        long day = ChronoUnit.DAYS.between(delivered, received);
        if (back.stream().anyMatch(i -> i.path("personalised").asBoolean())) {
            return OptionalInt.of(4);
        }
        if (day > SALE_DAYS && back.stream().anyMatch(i -> i.path("sale").asBoolean())) {
            return OptionalInt.of(5);
        }
        if (day > DAYS) {
            return OptionalInt.of(1);
        }
        if (facts.path("opened").asBoolean()) {
            return OptionalInt.of(2);
        }
        return OptionalInt.of(back.size() < order.path("items").size() ? 3 : 1);
    }

    private static LocalDate date(JsonNode day) {
        return day.isTextual() ? LocalDate.parse(day.asText()) : null;
    }

    /** The items the customer names, as the order has them; all of them where none is recognised. */
    private static List<JsonNode> goingBack(JsonNode order, JsonNode facts) {
        List<String> named = new ArrayList<>();
        facts.path("items").forEach(i -> named.add(i.asText()));
        List<JsonNode> all = new ArrayList<>();
        order.path("items").forEach(all::add);
        List<JsonNode> back = all.stream().filter(i -> named.contains(i.path("name").asText())).toList();
        return back.isEmpty() ? all : back;
    }
}
