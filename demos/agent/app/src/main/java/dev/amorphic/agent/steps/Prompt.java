package dev.amorphic.agent.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.access.Handler;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import java.util.function.UnaryOperator;

/**
 * A step that is a prompt on a language model. It puts together what its model was sent, and answers with what the model
 * was recorded answering (decision 5). With no such recording it says so, and the run stops there: it never guesses.
 */
final class Prompt implements Handler {

    /** Starts the error of a step whose answer isn't recorded. */
    static final String NOT_RECORDED = "not recorded";

    /** The aspect of a reply that says what the answer took. */
    static final String TOKENS = "tokens";

    private static final Address TOKENS_SCHEMA = Address.parse("pkg:schema/tokens@1.0");
    private static final String RECORDING = "recording";

    private final String identity;
    private final Recordings recordings;
    private final Address replySchema;
    private final UnaryOperator<ObjectNode> sent;

    /** @param sent what the model is sent, made from the request without its {@code recording} */
    Prompt(String identity, Recordings recordings, Address replySchema, UnaryOperator<ObjectNode> sent) {
        this.identity = identity;
        this.recordings = recordings;
        this.replySchema = replySchema;
        this.sent = sent;
    }

    @Override
    public Envelope handle(Envelope request) {
        JsonNode body = request.primary().body();
        String ticket = body.path(RECORDING).path("ticket").asText();
        int run = body.path(RECORDING).path("run").asInt();
        ObjectNode asked = body.deepCopy();
        asked.remove(RECORDING);
        return recordings.answer(ticket, run, sent.apply(asked))
                .map(r -> took(Envelope.reply(request, new Aspect(replySchema, r.answer())), r.tokens()))
                .orElseGet(() -> Envelope.error(request, NOT_RECORDED + ": what " + identity + " says to " + ticket
                        + ", run " + run));
    }

    private static Envelope took(Envelope reply, Recordings.Tokens tokens) {
        return tokens == null ? reply : reply.with(TOKENS, new Aspect(TOKENS_SCHEMA, Envelope.body()
                .put("input", tokens.input()).put("output", tokens.output()).put("thinking", tokens.thinking())));
    }
}
