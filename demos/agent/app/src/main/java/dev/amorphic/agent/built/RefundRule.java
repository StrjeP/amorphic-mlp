package dev.amorphic.agent.built;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.access.Handler;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.Quality;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The check that finance asked for, built to order by a coding agent from the demand: its contract, and {@code policy.md}. It
 * reads a reply that promises money or goods against the policy, and passes it on as it is or stops it, naming the clause. It
 * asks no model anything, so it says the same every time.
 *
 * <p>Two versions were delivered. The first gives every item 30 days, and so misses that items bought in a sale have 14.
 */
public final class RefundRule {

    private static final Address REPLY = Address.parse("pkg:schema/refund-rule-reply@1.0");
    private static final Set<String> PROMISES = Set.of("refund", "partial refund", "replace");
    private static final int DAYS = 30;
    private static final int SALE_DAYS = 14;
    private static final BigDecimal MOST = new BigDecimal("250");

    /** Why a reply is stopped. */
    record Against(int clause, String why) {}

    private final boolean saleItems;

    private RefundRule(boolean saleItems) {
        this.saleItems = saleItems;
    }

    public static Map<Address, Handler> all() {
        Map<Address, Handler> versions = new LinkedHashMap<>();
        versions.put(Address.parse("pkg:support/refund-rule@1.0?lang=java"), new RefundRule(false)::check);
        versions.put(Address.parse("pkg:support/refund-rule@1.1?lang=java"), new RefundRule(true)::check);
        return versions;
    }

    private Envelope check(Envelope request) {
        JsonNode body = request.primary().body();
        JsonNode reply = body.path("support-reply");
        Optional<Against> against = against(reply.path("decision").asText(), body.path("ticket"), body.path("facts"));
        Quality found = Quality.of(Quality.Fact.of("support-reply", "policy-checked", against.isEmpty(),
                against.map(a -> Map.of("clause", (long) a.clause())).orElse(Map.of())));
        ObjectNode same = Envelope.body();
        same.set("support-reply", reply.deepCopy());
        return found.on(against.map(a -> Envelope.error(request, "clause " + a.clause() + ": " + a.why()))
                .orElseGet(() -> Envelope.reply(request, new Aspect(REPLY, same))));
    }

    /** What the policy has against promising {@code decision}, its clauses in the order the policy gives them. */
    private Optional<Against> against(String decision, JsonNode ticket, JsonNode facts) {
        if (!PROMISES.contains(decision)) {
            return Optional.empty();
        }
        JsonNode order = ticket.path("order");
        boolean forMoney = facts.path("asks").asText().equals("money-back");
        if (!facts.path("mentions").asText("none").equals("none")) {
            return stop(8, "the customer mentions a " + facts.path("mentions").asText());
        }
        if (!order.isObject()) {
            return stop(8, "there is no order to check it against");
        }
        String delivered = order.path("delivered").asText(null);
        String said = facts.path("delivered_on").asText(null);
        if (said != null && delivered != null && !said.equals(delivered)) {
            return stop(8, "the customer says it came on " + said + ", and our record says " + delivered);
        }
        List<JsonNode> back = goingBack(order, facts);
        BigDecimal price = back.stream().map(i -> i.path("price").decimalValue()).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (forMoney && price.compareTo(MOST) > 0) {
            return stop(8, "£" + price.setScale(2) + " is more than £" + MOST);
        }
        if (facts.path("asks").asText().equals("help")) {
            return stop(8, "the customer hasn't asked for money or a new item");
        }
        if (delivered == null) {
            return stop(8, "our record doesn't say it has been delivered");
        }
        if (facts.path("asks").asText().equals("delivery-fee")) {
            return LocalDate.parse(delivered).isAfter(LocalDate.parse(order.path("promised").asText())) ? Optional.empty()
                    : stop(6, "it came by the day promised");
        }
        long day = ChronoUnit.DAYS.between(LocalDate.parse(delivered), LocalDate.parse(ticket.path("received").asText()));
        if (facts.path("damaged").asBoolean()) {
            return day > DAYS ? stop(7, "reported on day " + day + ", and the policy gives " + DAYS) : Optional.empty();
        }
        if (decision.equals("replace")) {
            return stop(8, "a new item is only for one that came damaged");
        }
        if (back.stream().anyMatch(i -> i.path("personalised").asBoolean())) {
            return stop(4, "it was made for one customer");
        }
        if (saleItems && day > SALE_DAYS && back.stream().anyMatch(i -> i.path("sale").asBoolean())) {
            return stop(5, "bought in a sale, so it has " + SALE_DAYS + " days, and this is day " + day);
        }
        if (day > DAYS) {
            return stop(1, "it is day " + day + ", and the policy gives " + DAYS);
        }
        if (decision.equals("refund") && facts.path("opened").asBoolean()) {
            return stop(2, "it has been opened, so not all of the price is due");
        }
        if (decision.equals("refund") && back.size() < order.path("items").size()) {
            return stop(3, "only part of the order is coming back");
        }
        return Optional.empty();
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

    private static Optional<Against> stop(int clause, String why) {
        return Optional.of(new Against(clause, why));
    }
}
