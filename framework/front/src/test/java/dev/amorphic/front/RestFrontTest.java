package dev.amorphic.front;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.access.AccessException;
import dev.amorphic.access.AdapterBinding;
import dev.amorphic.access.AdapterSpec;
import dev.amorphic.access.Handler;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** One REST layer answers for two different modules, and has no code for either. */
class RestFrontTest {

    @TempDir
    Path dir;

    private RestFront larder() throws IOException {
        return RestFront.start(Kitchen.larder(dir), Kitchen.SHELF, "/larder", Kitchen.HERE);
    }

    @Test
    void aRequestThatIsOnlyTextIsAWebAddress() throws IOException {
        try (RestFront front = larder()) {
            assertThat(Kitchen.get(front.url() + "?shelf=top")).isEqualTo("200 {\"shelf\":\"top\",\"has\":[\"flour\",\"jam\"]}");
            assertThat(Kitchen.get(front.url() + "?shelf=jam+%26%20bread,%2050%25%20off")).startsWith("200 ").contains("toast");
            assertThat(Kitchen.get(front.url() + "?shelf=cr%C3%A8me%20br%C3%BBl%C3%A9e")).startsWith("200 ").contains("crème");
        }
    }

    static final InstanceRef WHO = new InstanceRef("pkg:instance/larder-over-rest-1", Address.parse("pkg:recipe/larder-over-rest@1.0"), null);
    static final InstanceRef PART = new InstanceRef("pkg:instance/larder-1.0?host=larder-over-rest-1",
            Address.parse("pkg:kitchen/larder@1.0?lang=java"), null);

    @Test
    void oneThatIsAProgramOfItsOwnSaysWhoItIs() throws IOException {
        try (RestFront front = RestFront.start(Kitchen.larder(dir), Kitchen.SHELF, "/larder", Kitchen.HERE, WHO, java.util.List.of(PART))) {
            String base = front.url().toString().replace("/larder", "");
            assertThat(Kitchen.get(base + "/health")).isEqualTo("200 {\"status\":\"UP\"}");
            assertThat(Kitchen.get(base + "/meta")).isEqualTo("200 {\"address\":\"pkg:instance/larder-over-rest-1\",\"realises\":"
                    + "\"pkg:recipe/larder-over-rest@1.0\",\"parts\":[{\"address\":\"pkg:instance/larder-1.0?host=larder-over-rest-1\","
                    + "\"realises\":\"pkg:kitchen/larder@1.0?lang=java\"}]}");
            assertThat(Kitchen.get(front.url() + "?shelf=top")).startsWith("200 ");
        }
        try (RestFront front = larder()) {
            assertThat(Kitchen.get(front.url().toString().replace("/larder", "/meta"))).startsWith("404 ");
        }
        for (String path : new String[] {"/health", "/meta"}) {
            assertThatThrownBy(() -> RestFront.start(Kitchen.larder(dir), Kitchen.SHELF, path, Kitchen.HERE))
                    .hasMessage(path + " is where it says how it is, so a module can't be asked there");
        }
    }

    /** What whoever starts it sends is what it reads, and it answers as it was told to. */
    @Test
    void aProgramOfItsOwnIsToldWhatToRun() throws IOException {
        Serve.What sent = new Serve.What(WHO, PART, Echo.class.getName(), Map.of("says", "über"),
                Address.parse("pkg:schema/larder-request@1.0"), Kitchen.LARDER_REQUEST, "/larder", 0);
        Serve.What read = Serve.What.read(new java.io.ByteArrayInputStream(sent.json()));

        assertThat(read).isEqualTo(sent);
        try (RestFront front = Serve.start(read)) {
            assertThat(Kitchen.get(front.url() + "?shelf=top")).isEqualTo("200 {\"says\":\"über\",\"shelf\":\"top\"}");
            assertThat(Kitchen.get(front.url().toString().replace("/larder", "/meta"))).contains("larder-over-rest-1");
            // Only from this computer, and not by its address on a network, if it has one.
            for (var card : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                for (var address : java.util.Collections.list(card.getInetAddresses())) {
                    if (address instanceof java.net.Inet4Address && !address.isLoopbackAddress()) {
                        assertThatThrownBy(() -> new java.net.Socket(address, front.url().getPort()).close())
                                .isInstanceOf(java.net.ConnectException.class);
                    }
                }
            }
        }
    }

    public static final class Echo implements dev.amorphic.access.Starter {
        @Override
        public Handler start(Map<String, String> settings) {
            return r -> Envelope.reply(r, new Aspect(Address.parse("pkg:schema/echo@1.0"), Envelope.body().put("says", settings.get("says"))
                    .put("shelf", r.primary().body().path("shelf").asText())));
        }
    }

    @Test
    void howItIsCalledIsWorkedOutToo() {
        assertThat(RestForm.path(Address.parse("pkg:kitchen/larder@1.0"))).isEqualTo("/larder");
        assertThat(Kitchen.SHELF.access("/larder")).hasToString("{\"via\":\"adapter\",\"adapter\":{\"method\":\"GET\","
                + "\"path\":\"/larder\",\"query\":{\"shelf\":\"shelf\"}}}");
        assertThat(Kitchen.THINGS.access("/scales")).hasToString("{\"via\":\"adapter\",\"adapter\":{\"method\":\"POST\","
                + "\"path\":\"/scales\"}}");
        assertThat(Kitchen.SHELF.inWords("/larder")).isEqualTo("GET /larder?shelf=...");
        assertThat(Kitchen.THINGS.inWords("/scales")).isEqualTo("POST /scales");
        assertThat(RestForm.of(Address.parse("pkg:schema/x@1.0"), "{ \"type\": \"object\", \"properties\": {} }").inWords("/x"))
                .isEqualTo("GET /x");
    }

    @Test
    void anyOtherRequestIsSentAsABody() {
        try (RestFront front = RestFront.start(Kitchen.scales(), Kitchen.THINGS, "/kitchen/scales", Kitchen.HERE)) {
            assertThat(Kitchen.post(front.url(), "{\"things\":[{\"name\":\"flour\",\"grams\":500},{\"name\":\"egg\",\"grams\":62.5}]}"))
                    .isEqualTo("200 {\"grams\":562.5}");
            assertThat(Kitchen.post(front.url(), "{\"things\":[]}")).isEqualTo("400 {\"error\":\"there is nothing on the scales\"}");
            assertThat(Kitchen.get(front.url().toString())).isEqualTo("405 {\"error\":\"ask with POST\"}");
        }
    }

    @Test
    void aRefusalComesBackWithTheModulesOwnReason() throws IOException {
        try (RestFront front = larder()) {
            assertThat(Kitchen.get(front.url() + "?shelf=cellar")).isEqualTo("400 {\"error\":\"there is no shelf called cellar\"}");
            assertThat(Kitchen.get(front.url().toString())).isEqualTo("400 {\"error\":\"say which shelf\"}");
            assertThat(Kitchen.get(front.url() + "?")).isEqualTo("400 {\"error\":\"say which shelf\"}");
        }
    }

    @Test
    void aModuleThatBreaksCantBeMistakenForAnAnswerAndTheCallerIsntToldHow() {
        Handler secretive = r -> {
            throw new IllegalStateException("password=jam");
        };
        for (Handler broken : new Handler[] {secretive, r -> null, r -> {
            throw new NoClassDefFoundError("password");
        }}) {
            try (RestFront front = RestFront.start(broken, Kitchen.SHELF, "/larder", Kitchen.HERE)) {
                assertThat(Kitchen.get(front.url() + "?shelf=top")).isEqualTo("500 {\"error\":\"it broke, and couldn't answer\"}");
            }
        }
    }

    @Test
    void whatCantBeUnderstoodIsRefusedAndNotGuessedAt() throws IOException {
        try (RestFront front = larder()) {
            assertThat(Kitchen.get(front.url() + "?shelf=top&shelf=cellar")).isEqualTo("400 {\"error\":\"shelf is given twice\"}");
            assertThat(Kitchen.get(front.url() + "?shelf")).startsWith("400 ").contains("'shelf' isn't a name and a value");
            assertThat(Kitchen.get(front.url() + "?=top")).startsWith("400 ").contains("isn't a name and a value");
            assertThat(Kitchen.get(front.url() + "?shelf=top&")).startsWith("400 ").contains("isn't a name and a value");
            assertThat(Kitchen.get(front.url() + "/top?shelf=top")).isEqualTo("404 {\"error\":\"there is nothing here: ask /larder\"}");
            HttpResponse<String> put = Kitchen.send(HttpRequest.newBuilder(front.url()).PUT(HttpRequest.BodyPublishers.noBody()));
            assertThat(put.statusCode()).isEqualTo(405);
            assertThat(put.headers().firstValue("Allow")).contains("GET");
            HttpResponse<String> head = Kitchen.send(HttpRequest.newBuilder(front.url()).method("HEAD",
                    HttpRequest.BodyPublishers.noBody()));
            assertThat(head.statusCode()).isEqualTo(405);
        }
        try (RestFront front = RestFront.start(Kitchen.scales(), Kitchen.THINGS, "/scales", Kitchen.HERE)) {
            assertThat(Kitchen.post(front.url(), "flour")).isEqualTo("400 {\"error\":\"what was sent isn't JSON\"}");
            assertThat(Kitchen.post(front.url(), "")).isEqualTo("400 {\"error\":\"what was sent isn't a JSON object\"}");
            assertThat(Kitchen.post(front.url(), "[]")).isEqualTo("400 {\"error\":\"what was sent isn't a JSON object\"}");
            assertThat(Kitchen.post(front.url(), "{\"things\":[],\"things\":[1]}")).startsWith("400 ").contains("isn't JSON");
            assertThat(Kitchen.post(front.url(), "{} {}")).startsWith("400 ").contains("isn't JSON");
            assertThat(Kitchen.post(front.url(), "\"" + "x".repeat(RestFront.MOST - 1) + "\"")).startsWith("413 ")
                    .contains("the most is 1000000 bytes");
        }
    }

    @Test
    void nobodyInBetweenKeepsAnAnswer() throws IOException {
        try (RestFront front = larder()) {
            assertThat(Kitchen.send(HttpRequest.newBuilder(URI.create(front.url() + "?shelf=top"))).headers().map())
                    .containsEntry("cache-control", java.util.List.of("no-store"))
                    .containsEntry("content-type", java.util.List.of("application/json"));
        }
    }

    /** An adapter lets our callers use somebody's REST service, so it can use this one, and gets the module's own answer. */
    @Test
    void anAdapterAndAFrontUndoEachOther() throws IOException {
        Address reply = Address.parse("pkg:schema/larder-reply@1.0");
        Handler larder = Kitchen.larder(dir);
        try (RestFront front = RestFront.start(larder, Kitchen.SHELF, "/larder", Kitchen.HERE);
                RestFront broken = RestFront.start(r -> null, Kitchen.SHELF, "/larder", Kitchen.HERE)) {
            AdapterSpec spec = new AdapterSpec("GET", "/larder", Map.of("shelf", "shelf"), Map.of("shelf", "shelf", "has", "has"),
                    reply);
            for (String shelf : Stream.of("top", "crème brûlée", "cellar").toList()) {
                Envelope asked = Envelope.request(new Aspect(Kitchen.SHELF.request(), Envelope.body().put("shelf", shelf)));
                Envelope through = new AdapterBinding(front.url().resolve("/").toString(), spec).invoke(reply, asked).envelope();
                assertThat(through.primary()).isEqualTo(larder.handle(asked).primary());
            }
            Envelope asked = Envelope.request(new Aspect(Kitchen.SHELF.request(), Envelope.body().put("shelf", "top")));
            assertThatThrownBy(() -> new AdapterBinding(broken.url().resolve("/").toString(), spec).invoke(reply, asked))
                    .isInstanceOf(AccessException.class).hasMessageContaining("answered 500");
        }
    }

    @Test
    void itIsStartedSomewhereSensibleOrNotAtAll() throws IOException {
        for (String path : new String[] {null, "", "larder", "/", "/larder/", "/Larder", "/larder?shelf=top"}) {
            assertThatThrownBy(() -> RestFront.start(r -> r, Kitchen.SHELF, path, Kitchen.HERE))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("isn't a path, such as /larder");
        }
        try (RestFront front = larder()) {
            var taken = new java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), front.url().getPort());
            assertThatThrownBy(() -> RestFront.start(r -> r, Kitchen.SHELF, "/larder", taken))
                    .isInstanceOf(IllegalStateException.class).hasMessageStartingWith("nothing can be started at ");
        }
    }

    @Test
    void onceItIsClosedNobodyCanAskIt() throws IOException {
        RestFront front = larder();
        front.close();
        assertThatThrownBy(() -> Kitchen.get(front.url() + "?shelf=top")).hasCauseInstanceOf(java.net.ConnectException.class);
    }

    @Test
    void howItIsAskedIsWorkedOutFromTheRequestsSchema() {
        Address request = Address.parse("pkg:schema/x@1.0");
        assertThat(RestForm.of(request, "{ \"type\": \"object\", \"properties\": {} }").method()).isEqualTo("GET");
        assertThat(RestForm.of(request, Kitchen.LARDER_REQUEST).method()).isEqualTo("GET");
        assertThat(RestForm.of(request, Kitchen.SCALES_REQUEST).method()).isEqualTo("POST");
        assertThat(RestForm.of(request, "{ \"type\": \"object\", \"properties\": { \"a\": { \"type\": \"string\" },"
                + " \"b\": { \"type\": \"integer\" } } }").method()).isEqualTo("POST");
        // Nothing is said about its parts, so they may be anything.
        assertThat(RestForm.of(request, "{ \"type\": \"object\" }").method()).isEqualTo("POST");
        assertThat(RestForm.of(request, Kitchen.LARDER_REQUEST).asked("")).isEmpty();
        assertThatThrownBy(() -> RestForm.of(request, "{ \"type\": \"array\" }"))
                .hasMessage("pkg:schema/x@1.0 isn't a request with named parts, so it can't be asked over REST");
        assertThatThrownBy(() -> RestForm.of(request, "{")).hasMessageStartingWith("pkg:schema/x@1.0 can't be read: ");
    }
}
