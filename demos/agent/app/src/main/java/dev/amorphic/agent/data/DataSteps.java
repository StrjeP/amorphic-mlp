package dev.amorphic.agent.data;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.access.Handler;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.Quality;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The data team's steps, written as code so they could share tickets for analysis. They run in the app, and no recipe
 * uses them until something calls for them.
 */
public final class DataSteps {

    private static final Address ANONYMISED = Address.parse("pkg:schema/anonymised-ticket@1.0");
    private static final Address REPLY = Address.parse("pkg:schema/support-reply@1.0");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\[(?:email|card|phone|address|name)-\\d+]");

    private static final Address CHECKED = Address.parse("pkg:schema/card-check-reply@1.0");
    /** Thirteen digits or more, however they are spaced: longer than any phone number, order or date. */
    private static final Pattern CARD = Pattern.compile("(?<!\\d)\\d(?:[ -]?\\d){12,18}(?!\\d)");

    private DataSteps() {}

    public static Map<Address, Handler> all() {
        Map<Address, Handler> steps = new LinkedHashMap<>();
        steps.put(Address.parse("pkg:data/anonymise@1.0?lang=java"), DataSteps::anonymise);
        steps.put(Address.parse("pkg:data/restore@1.0?lang=java"), DataSteps::restore);
        steps.put(Address.parse("pkg:data/card-check@1.0?lang=java"), DataSteps::cardCheck);
        return steps;
    }

    /** Gives back the ticket with placeholders, what they stand for apart from it, and a fact saying what was removed. */
    private static Envelope anonymise(Envelope request) {
        JsonNode body = request.primary().body();
        Anonymiser.Anonymised done = new Anonymiser().anonymise(body.path("ticket").path("message").asText());
        ObjectNode out = Envelope.body();
        ObjectNode ticket = body.path("ticket").deepCopy();
        ticket.put("message", done.text());
        out.set("ticket", ticket);
        ObjectNode details = out.putObject("details");
        done.details().forEach(details::put);
        Map<String, Long> measured = new LinkedHashMap<>();
        done.removed().forEach((detail, n) -> measured.put(detail.word() + "_removed", n.longValue()));
        return Quality.of(Quality.Fact.of("ticket/" + body.path("id").asText(), "anonymised", true, measured))
                .on(Envelope.reply(request, new Aspect(ANONYMISED, out)));
    }

    /** @param stopped whether the card check stops it, so that it is never sent */
    public record Sent(String message, boolean stopped) {}

    /** What becomes of {@code message} on its way to a model that may only be sent anonymised tickets. */
    public static Sent sent(String message) {
        String text = new Anonymiser().anonymise(message).text();
        return new Sent(text, holdsCard(text));
    }

    /** Whether {@code message} still holds something that looks like a card number. */
    static boolean holdsCard(String message) {
        return CARD.matcher(message).find();
    }

    /** Stops a ticket that still holds a card number, so that no step after it is sent it. The number itself is never repeated. */
    private static Envelope cardCheck(Envelope request) {
        JsonNode body = request.primary().body();
        boolean found = holdsCard(body.path("ticket").path("message").asText());
        ObjectNode same = Envelope.body();
        same.set("ticket", body.path("ticket").deepCopy());
        return Quality.of(Quality.Fact.of("ticket/" + body.path("id").asText(), "card-free", !found, Map.of()))
                .on(found ? Envelope.error(request, "the message still holds what looks like a card number")
                        : Envelope.reply(request, new Aspect(CHECKED, same)));
    }

    /** Puts the details back. A placeholder nothing stands for is an error: no customer is sent one. */
    private static Envelope restore(Envelope request) {
        JsonNode body = request.primary().body();
        ObjectNode reply = body.path("reply").deepCopy();
        StringBuilder text = new StringBuilder();
        Matcher m = PLACEHOLDER.matcher(reply.path("reply").asText());
        while (m.find()) {
            JsonNode detail = body.path("details").path(m.group());
            if (!detail.isTextual()) {
                return Envelope.error(request, "the reply has " + m.group() + ", and nothing says what it stands for");
            }
            m.appendReplacement(text, Matcher.quoteReplacement(detail.asText()));
        }
        reply.put("reply", m.appendTail(text).toString());
        return Envelope.reply(request, new Aspect(REPLY, reply));
    }
}
