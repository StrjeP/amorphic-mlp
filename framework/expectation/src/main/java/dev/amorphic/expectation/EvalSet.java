package dev.amorphic.expectation;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Cases whose right answers are known, and can be told from the wrong ones by comparing: what to send, and what has to come
 * back. They are sent to what is running, so a case must be a question, and never something that changes anything.
 *
 * @param address the address of the cases, pinned to a version of them, so that runs over them can be compared
 * @param asks    the schema of what is sent
 * @param replies the schema of the answers
 */
public record EvalSet(Address address, Address asks, Address replies, List<Case> cases) {

    /** One case. {@code slice} is the kind of case it is. An answer may have more in it than {@code answer}. */
    public record Case(String id, String slice, JsonNode ask, JsonNode answer) {

        public Case {
            if (id == null || slice == null || ask == null || answer == null || !answer.isObject() || answer.isEmpty()) {
                throw new IllegalArgumentException("a case has an id, a slice, what to ask and the right answer");
            }
        }
    }

    public EvalSet {
        if (address == null || !address.isPinned() || asks == null || replies == null) {
            throw new IllegalArgumentException("an eval set has an address with a version, and the schemas of what is asked"
                    + " and of the answers; got " + address);
        }
        cases = List.copyOf(cases);
        if (cases.isEmpty()) {
            throw new IllegalArgumentException(address + " has no cases, so nothing could be shown by it");
        }
    }

    /** As a specification has them in the catalogue: {@code address}, {@code asks}, {@code replies}, {@code cases}. */
    public static EvalSet read(JsonNode n) {
        List<Case> cases = new ArrayList<>();
        n.path("cases").forEach(c -> cases.add(new Case(c.path("id").asText(null), c.path("slice").asText(null),
                c.get("ask"), c.get("answer"))));
        return new EvalSet(Address.parse(n.path("address").asText()), Address.parse(n.path("asks").asText()),
                Address.parse(n.path("replies").asText()), cases);
    }

    /**
     * Sends every case once to one instance, and says how it did. An answer that is an error is wrong. If the instance can't
     * be reached, {@code send} throws, and then there is no run: nothing was shown either way.
     */
    public EvalRun run(String instance, Address realises, UnaryOperator<Envelope> send) {
        List<EvalRun.Case> results = new ArrayList<>();
        for (Case c : cases) {
            Envelope reply = send.apply(Envelope.request(new Aspect(asks, c.ask().deepCopy())));
            results.add(new EvalRun.Case(c.id(), c.slice(), right(c, reply) ? EvalRun.Result.RIGHT : EvalRun.Result.WRONG));
        }
        return new EvalRun(instance, realises, null, address, results);
    }

    private boolean right(Case c, Envelope reply) {
        if (reply.isError() || !replies.equals(reply.primary().schema())) {
            return false;
        }
        JsonNode said = reply.primary().body();
        for (Map.Entry<String, JsonNode> field : c.answer().properties()) {
            if (!field.getValue().equals(said.get(field.getKey()))) {
                return false;
            }
        }
        return true;
    }
}
