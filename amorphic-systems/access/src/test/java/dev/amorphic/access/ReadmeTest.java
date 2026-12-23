package dev.amorphic.access;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.EnvelopeJson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Keeps the example in README.md true: the request on the page is sent in all three ways, and gets the page's answers. */
class ReadmeTest {

    static final Address BAKE = Address.parse("pkg:kitchen/bake@1.1");
    static final Address BAKED = Address.parse("pkg:schema/bake-reply@1.0");

    /** The step itself: an oven that takes up to 60 minutes. */
    static Envelope bake(Envelope request) {
        int minutes = request.primary().body().path("minutes").asInt();
        return minutes > 60 ? Envelope.error(request, "that would burn it")
                : Envelope.reply(request, new Aspect(BAKED, Envelope.body().put("bread", "baked for " + minutes + " minutes")));
    }

    static String answer(Invoker oven, Envelope request) {
        Envelope reply = oven.invoke(BAKE, request).envelope();
        assertThat(reply.causedBy()).containsExactly(request.id());
        return reply.errorReason().map(why -> "error: " + why).orElseGet(() -> reply.primary().body().path("bread").asText());
    }

    @Test
    void theRequestOnThePageGetsTheSameAnswerHoweverItIsSent() throws IOException {
        String page = Files.readString(Path.of("README.md"));
        String json = page.substring(page.indexOf("```json\n") + 8);
        Envelope request = EnvelopeJson.read(json.substring(0, json.indexOf("```")));
        Envelope tooLong = Envelope.request(new Aspect(request.primary().schema(), Envelope.body().put("minutes", 90)));

        Invoker local = new LocalBinding(ReadmeTest::bake);
        try (Stub service = new Stub(seen -> new Stub.Answer(200, EnvelopeJson.write(bake(EnvelopeJson.read(seen.body())))));
                Stub plain = new Stub(seen -> new Stub.Answer(200, "{\"result\": \"baked for "
                        + seen.query().replace("time=", "") + " minutes\"}"))) {
            Invoker remote = new RemoteBinding(service.url);
            Invoker adapter = new AdapterBinding(plain.url,
                    new AdapterSpec("GET", "/oven", Map.of("minutes", "time"), Map.of("result", "bread"), BAKED));
            String answers = String.join("\n",
                    "in the same program:                " + answer(local, request),
                    "across the network:                 " + answer(remote, request),
                    "a web service that isn't ours:      " + answer(adapter, request),
                    "asked for 90 minutes:               " + answer(local, tooLong));

            assertThat(page).contains("```text\n" + answers + "\n```");
        }
    }
}
