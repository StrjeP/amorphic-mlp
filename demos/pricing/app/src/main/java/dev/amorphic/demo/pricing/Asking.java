package dev.amorphic.demo.pricing;

import dev.amorphic.access.AccessException;
import dev.amorphic.access.Reply;
import dev.amorphic.addressing.Address;
import dev.amorphic.concierge.Answer;
import dev.amorphic.concierge.Request;
import dev.amorphic.envelope.InstanceRef;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * A caller that says what it needs (spec 07). It asks the Concierge, reads the directions, and makes the call itself,
 * past the address table. Things may have changed since the directions were given, so it checks that who answers is who
 * it was sent to, and asks again once if not. Nothing here is counted as evidence.
 */
public final class Asking {

    /** How often it asks: once, and once more if the version has gone. */
    static final int TRIES = 2;

    /**
     * How it went.
     *
     * @param answer     the last answer from the Concierge
     * @param gone       what went wrong each time a version couldn't be reached where the directions said
     * @param answeredBy who gave the price, as it said itself
     * @param amount     the price; null if there is none
     * @param refused    why the version itself said no, such as a currency it doesn't know; null if it didn't
     */
    public record Outcome(Answer answer, List<String> gone, InstanceRef answeredBy, BigDecimal amount, String refused) {

        public Outcome {
            gone = List.copyOf(gone);
        }

        /** There were directions, but nobody could be reached by following them. */
        public boolean failed() {
            return answer instanceof Answer.Directions && amount == null && refused == null;
        }
    }

    private final Function<Request, Answer> concierge;
    private final Function<Answer.Directions, Bound> connect;

    /** @param connect reaches a version where the directions say, and checks who is there */
    public Asking(Function<Request, Answer> concierge, Function<Answer.Directions, Bound> connect) {
        this.concierge = concierge;
        this.connect = connect;
    }

    public Outcome price(Request request, String requestId, BigDecimal amount, String from, String to) {
        List<String> gone = new ArrayList<>();
        Answer answer;
        do {
            answer = concierge.apply(request);
            if (!(answer instanceof Answer.Directions d)) {
                break;
            }
            try {
                Bound there = connect.apply(d);
                Reply reply = there.invoker().invoke(d.version(), PricingEnvelopes.request(requestId, amount, from, to));
                InstanceRef who = InstanceRef.from(reply.envelope()).orElse(there.instance());
                check(d.version(), who);
                return new Outcome(d, gone, who, PricingEnvelopes.amount(reply), null);
            } catch (PricingRejectedException e) {
                return new Outcome(d, gone, null, null, e.getMessage());
            } catch (AccessException | AddressTableException e) {
                gone.add(e.getMessage());
            }
        } while (gone.size() < TRIES);
        return new Outcome(answer, gone, null, null, null);
    }

    private static void check(Address sentTo, InstanceRef who) {
        if (who != null && !who.realises().equals(sentTo)) {
            throw new AccessException("sent to " + sentTo + ", but " + who.realises() + " answered");
        }
    }
}
