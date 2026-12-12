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
 * The data team's two steps, written as code so they could share tickets for analysis. They run in the app, and no recipe
 * uses them.
 */
public final class DataSteps {

    private static final Address ANONYMISED = Address.parse("pkg:schema/anonymised-ticket@1.0");
    private static final Address REPLY = Address.parse("pkg:schema/support-reply@1.0");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\[(?:email|card|phone|address|name)-\\d+]");

    private DataSteps() {}

    public static Map<Address, Handler> all() {
        Map<Address, Handler> steps = new LinkedHashMap<>();
        steps.put(Address.parse("pkg:data/anonymise@1.0?lang=java"), DataSteps::anonymise);
        steps.put(Address.parse("pkg:data/restore@1.0?lang=java"), DataSteps::restore);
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
