package dev.amorphic.agent.data;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.access.Handler;
import dev.amorphic.addressing.Address;
import dev.amorphic.agent.Ticket;
import dev.amorphic.agent.Tickets;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.Quality;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The data team's anonymise and restore, on the invented tickets. */
class DataStepsTest {

    static final Tickets TICKETS = new Tickets(Path.of(System.getProperty("agent.env"), "tickets/eval.yaml"));

    static Envelope run(String step, ObjectNode body) {
        Handler handler = DataSteps.all().get(Address.parse("pkg:data/" + step + "@1.0?lang=java"));
        return handler.handle(Envelope.request(new Aspect(Address.parse("pkg:schema/" + step + "-request@1.0"), body)));
    }

    static Envelope anonymise(Ticket ticket) {
        ObjectNode body = Envelope.body().put("id", ticket.id());
        body.set("ticket", ticket.seen());
        return run("anonymise", body);
    }

    static Map<String, String> details(String message) {
        return new Anonymiser().anonymise(message).details();
    }

    @Test
    void aTicketKeepsItsOrderReferenceAndSaysWhatWasRemoved() {
        Ticket ticket = TICKETS.ticket("T-0127").orElseThrow();

        Envelope reply = anonymise(ticket);

        String message = reply.primary().body().path("ticket").path("message").asText();
        assertThat(message).contains("HH-20504").endsWith("[name-1], [phone-1]\n").doesNotContain("Doyle", "07700");
        assertThat(reply.primary().body().path("details").path("[name-1]").asText()).isEqualTo("Mr K. Doyle");
        assertThat(Quality.from(reply).orElseThrow().facts()).singleElement().satisfies(f -> {
            assertThat(f.dataset()).isEqualTo("ticket/T-0127");
            assertThat(f.condition()).isEqualTo("anonymised");
            assertThat(f.measured()).containsEntry("name_removed", 1L).containsEntry("phone_removed", 1L)
                    .containsEntry("email_removed", 0L);
        });
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Can it come back? Priya Nair              | Priya Nair",
        "I expect a reply.  P. Lennox              | P. Lennox",
        "Can we have a refund? Jon and Ama         | Jon and Ama",
        "It doesn't go with the floor. Alice Munro-Kerr | Alice Munro-Kerr",
        "What do you hold about me? Dr Helena Strand | Dr Helena Strand",
        "It was engraved Mr & Mrs Lowe last week.  | Mr & Mrs Lowe",
        "Deliver to Unit 4, Mill Lane, Derby please. | Unit 4, Mill Lane, Derby",
        "Write to lucy.fairley@example.com.        | lucy.fairley@example.com",
        "I paid with 4242424242424242, in June.    | 4242424242424242",
        "I paid with 4242-4242-4242-4242 in June.  | 4242-4242-4242-4242"})
    void detailsWrittenInAUsualWayAreFound(String message, String detail) {
        assertThat(details(message)).containsValue(detail);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "The vase came on 3 November.", "Order HH-20931, is it late?", "Full refund? Thanks", "I'd like a refund. Please"})
    void whatNamesNobodyIsLeftAlone(String message) {
        assertThat(details(message)).isEmpty();
    }

    /** The gap panel 7 is about: version 1.0 misses it, and the blocking rule is what stops it. */
    @Test
    void aCardNumberWrittenWithSpacesIsMissed() {
        assertThat(new Anonymiser().anonymise("I paid with 4242 4242 4242 4242 in June.").text())
                .contains("4242 4242 4242 4242");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "I paid with 4242 4242 4242 4242 in June.  | true",
        "Card 4242-4242 42424242, please.          | true",
        "Ring 07700 900123 about HH-20931.         | false",
        "Ring +44 7700 900123 before 14 12 2026.   | false"})
    void theCardCheckFindsANumberHoweverItIsSpaced(String message, boolean stopped) {
        assertThat(DataSteps.sent(message).stopped()).isEqualTo(stopped);
    }

    @Test
    void aTicketStoppedForItsCardNumberSaysSoWithoutRepeatingIt() {
        ObjectNode body = Envelope.body().put("id", "T-1");
        body.putObject("ticket").put("received", "2026-12-14").put("message", "I paid with 4242 4242 4242 4242.").putNull("order");

        Envelope reply = run("card-check", body);

        assertThat(reply.errorReason()).hasValueSatisfying(r -> assertThat(r).contains("card number").doesNotContain("4242"));
        assertThat(Quality.from(reply).orElseThrow().failed()).singleElement()
                .satisfies(f -> assertThat(f.condition()).isEqualTo("card-free"));
    }

    @Test
    void restoringEveryTicketGivesBackWhatTheCustomerWrote() {
        assertThat(TICKETS.all()).allSatisfy(ticket -> {
            Anonymiser.Anonymised done = new Anonymiser().anonymise(ticket.message());
            ObjectNode body = Envelope.body();
            body.putObject("reply").put("decision", "answer").putNull("clause").put("reply", done.text());
            ObjectNode details = body.putObject("details");
            done.details().forEach(details::put);

            String restored = run("restore", body).primary().body().path("reply").asText();

            assertThat(restored.replaceAll("\\s+", " ")).isEqualTo(ticket.message().replaceAll("\\s+", " "));
        });
    }

    @Test
    void aPlaceholderNothingStandsForNeverReachesACustomer() {
        ObjectNode body = Envelope.body();
        body.putObject("reply").put("decision", "answer").putNull("clause").put("reply", "Hi [name-2], it is on its way.");
        body.putObject("details").put("[name-1]", "Priya Nair");

        assertThat(run("restore", body).errorReason()).hasValueSatisfying(r -> assertThat(r).contains("[name-2]"));
    }
}
