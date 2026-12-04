package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Serving the catalogue, keeping a copy, and change events (spec 05). Neutral examples only. */
class CatalogueServingTest {

    static final Address CATALOGUE = Address.parse("pkg:amorphic/catalogue@0.1?lang=java");

    static final String ONE = """
            capabilities:
              greeter:
                kind: capability
                description: Says hello.
                versions:
                  - address: pkg:amorphic/greeter@1.0?lang=java
                    locations: [local]
            schemas:
              - address: pkg:schema/greeting-request@1.0
                file: schemas/greeting-request-1.0.json
            """;

    static final String TWO = ONE.replace("""
                    locations: [local]
            """, """
                    locations: [local]
                  - address: pkg:amorphic/greeter@1.1?lang=java
                    locations: [local]
            """);

    @TempDir
    Path dir;
    Path store;
    final TestClock clock = new TestClock();
    final List<String> events = new ArrayList<>();
    FileCatalogue catalogue;

    @BeforeEach
    void store() throws IOException {
        Files.createDirectories(dir.resolve("schemas"));
        Files.writeString(dir.resolve("schemas/greeting-request-1.0.json"), "{\"title\":\"a greeting request\"}");
        store = dir.resolve("catalogue.yaml");
        Files.writeString(store, ONE);
        catalogue = new FileCatalogue(store, CATALOGUE, clock, Runnable::run);
    }

    @AfterEach
    void close() {
        catalogue.close();
    }

    Subscriber recording(String id) {
        return new Subscriber() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public void changed(Address c, String version) {
                events.add(id + " " + version);
            }
        };
    }

    @Test
    void aReadIsTheWholeCatalogueWithSchemaContentAndAVersion() {
        CatalogueCopy copy = catalogue.read();
        assertThat(copy.address()).isEqualTo(CATALOGUE);
        assertThat(copy.version()).startsWith("sha256:").hasSize(7 + 64);
        assertThat(copy.catalogue().versions("greeter")).hasSize(1);
        assertThat(copy.catalogue().schema(Address.parse("pkg:schema/greeting-request@1.0")).chosen().orElseThrow()
                .text()).contains("a greeting request");
        // The same content always has the same version.
        assertThat(CatalogueCopy.of(CATALOGUE, Catalogue.tree(store)).version()).isEqualTo(copy.version());
    }

    @Test
    void theWireFormReadsBackToTheSameCopy() {
        CatalogueCopy copy = catalogue.read();
        CatalogueCopy back = CatalogueJson.readCopy(CatalogueJson.copy(copy).toString());
        assertThat(back.version()).isEqualTo(copy.version());
        assertThat(back.catalogue().addresses()).isEqualTo(copy.catalogue().addresses());
    }

    @Test
    void aCopyWhoseVersionDoesNotMatchItsContentIsRefused() {
        var wire = CatalogueJson.copy(catalogue.read()).put("version", "sha256:00");
        assertThatThrownBy(() -> CatalogueJson.readCopy(wire.toString()))
                .isInstanceOf(CatalogueUnavailableException.class).hasMessageContaining("its content is");
    }

    @Test
    void anEditThatAddsIsServedAndAnnouncedToSubscribers() throws IOException {
        catalogue.subscribe(recording("a"));
        String before = catalogue.read().version();
        assertThat(catalogue.check()).isFalse();

        Files.writeString(store, TWO);
        assertThat(catalogue.check()).isTrue();

        String after = catalogue.read().version();
        assertThat(after).isNotEqualTo(before);
        assertThat(catalogue.read().catalogue().versions("greeter")).hasSize(2);
        assertThat(events).containsExactly("a " + after);
        assertThat(catalogue.health().problem()).isNull();
    }

    @Test
    void withdrawingIsTheLogicalDeleteAndIsAllowed() throws IOException {
        Files.writeString(store, ONE.replace("    locations: [local]",
                "    locations: [local]\n        withdrawn: replaced"));
        assertThat(catalogue.check()).isTrue();
        assertThat(catalogue.read().catalogue().versions("greeter").get(0).isWithdrawn()).isTrue();
    }

    @Test
    void anEditThatRemovesAnAddressIsRefusedUntilPutRight() throws IOException {
        Files.writeString(store, TWO);
        catalogue.check();
        String served = catalogue.read().version();
        catalogue.subscribe(recording("a"));

        Files.writeString(store, ONE);
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.read().version()).isEqualTo(served);
        assertThat(events).isEmpty();
        assertThat(catalogue.health().problem()).contains("removes pkg:amorphic/greeter@1.1?lang=java")
                .contains("append only");

        Files.writeString(store, TWO);
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.health().problem()).isNull();
    }

    @Test
    void anEditThatCannotBeReadIsRefused() throws IOException {
        String served = catalogue.read().version();
        Files.writeString(store, "capabilities: [ nope");
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.read().version()).isEqualTo(served);
        assertThat(catalogue.health().problem()).contains("can't be read");
    }

    @Test
    void aLeaseThatIsNotRenewedRunsOut() throws IOException {
        catalogue.subscribe(recording("a"));
        clock.advance(FileCatalogue.LEASE.plusSeconds(1));
        Files.writeString(store, TWO);
        catalogue.check();
        assertThat(events).isEmpty();
        assertThat(catalogue.subscribers()).isEmpty();
    }

    @Test
    void aKeptCopyIsReadAgainOnlyWhenTheVersionChanges() throws IOException {
        CountingSource source = new CountingSource(catalogue);
        CatalogueCache kept = new CatalogueCache("reader", source, clock);
        assertThat(source.reads).isEqualTo(1);

        kept.renew();
        kept.changed(CATALOGUE, kept.copy().version());
        assertThat(source.reads).isEqualTo(1);

        // The change event reaches the reader, which reads once.
        Files.writeString(store, TWO);
        catalogue.check();
        assertThat(source.reads).isEqualTo(2);
        assertThat(kept.catalogue().versions("greeter")).hasSize(2);
        assertThat(kept.status().stale()).isFalse();
    }

    @Test
    void aMissedEventIsPutRightAtTheNextRenewal() throws IOException {
        CatalogueCache kept = new CatalogueCache("reader", catalogue, clock);
        catalogue.unsubscribe(kept); // as if the catalogue restarted and forgot its subscribers
        Files.writeString(store, TWO);
        catalogue.check();
        assertThat(kept.catalogue().versions("greeter")).hasSize(1);

        kept.renew();
        assertThat(kept.catalogue().versions("greeter")).hasSize(2);
    }

    @Test
    void aCatalogueThatCannotBeReachedLeavesTheCopyStale() {
        CountingSource source = new CountingSource(catalogue);
        CatalogueCache kept = new CatalogueCache("reader", source, clock);
        String version = kept.copy().version();

        source.down = true;
        clock.advance(Duration.ofSeconds(5));
        kept.renew();
        assertThat(kept.copy().version()).isEqualTo(version);
        assertThat(kept.status().stale()).isTrue();
        assertThat(kept.status().staleSince()).isEqualTo(clock.instant());
        assertThat(kept.status().error()).contains("down");

        source.down = false;
        kept.renew();
        assertThat(kept.status().stale()).isFalse();
    }

    @Test
    void aKeptCopyReportsTheProblemTheCatalogueReports() throws IOException {
        CatalogueCache kept = new CatalogueCache("reader", catalogue, clock);
        Files.writeString(store, "capabilities: [ nope");
        catalogue.check();
        kept.renew();
        assertThat(kept.status().problem()).contains("can't be read");
    }

    @Test
    void movingIsReadFirstSoAPlaceThatDoesNotAnswerChangesNothing() {
        CatalogueCache kept = new CatalogueCache("reader", catalogue, clock);
        CountingSource elsewhere = new CountingSource(catalogue);
        elsewhere.where = "somewhere else";
        elsewhere.down = true;
        assertThatThrownBy(() -> kept.prepare(elsewhere)).isInstanceOf(CatalogueUnavailableException.class);
        assertThat(kept.source()).isSameAs(catalogue);

        elsewhere.down = false;
        kept.commit(kept.prepare(elsewhere));
        assertThat(kept.source()).isSameAs(elsewhere);
        assertThat(kept.status().where()).isEqualTo("somewhere else");
        assertThat(catalogue.subscribers()).containsExactly("reader"); // through the counting source, same id
    }

    @Test
    void aRemoteCatalogueReadsAndSubscribesOverHttp() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/catalogue", x -> {
            byte[] body = CatalogueJson.copy(catalogue.read()).toString().getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(200, body.length);
            x.getResponseBody().write(body);
            x.close();
        });
        server.createContext("/subscriptions", x -> {
            String id = CatalogueJson.parse(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8))
                    .path("subscriber").asText();
            byte[] body = CatalogueJson.renewal(CATALOGUE, catalogue.subscribe(recording(id))).toString()
                    .getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(200, body.length);
            x.getResponseBody().write(body);
            x.close();
        });
        server.start();
        try {
            String url = "http://localhost:" + server.getAddress().getPort();
            RemoteCatalogue remote = new RemoteCatalogue(CATALOGUE, url);
            CatalogueCache kept = new CatalogueCache("http://reader/events", remote, clock);
            assertThat(kept.copy().version()).isEqualTo(catalogue.read().version());
            assertThat(kept.status().where()).isEqualTo("remote at " + url);
            assertThat(catalogue.subscribers()).containsExactly("http://reader/events");

            assertThatThrownBy(() -> new RemoteCatalogue(Address.parse("pkg:amorphic/catalogue@9.9?lang=java"), url)
                    .read()).hasMessageContaining("not pkg:amorphic/catalogue@9.9");
        } finally {
            server.stop(0);
        }
        assertThatThrownBy(() -> new RemoteCatalogue(CATALOGUE, "http://localhost:1").read())
                .isInstanceOf(CatalogueUnavailableException.class).hasMessageContaining("can't be reached");
    }

    /** Passes through to a catalogue, counting reads; can be made to fail as if it couldn't be reached. */
    static final class CountingSource implements CatalogueSource {
        final FileCatalogue inner;
        int reads;
        boolean down;
        String where = "counting";

        CountingSource(FileCatalogue inner) {
            this.inner = inner;
        }

        @Override
        public Address address() {
            return inner.address();
        }

        @Override
        public String describe() {
            return where;
        }

        @Override
        public CatalogueCopy read() {
            check();
            reads++;
            return inner.read();
        }

        @Override
        public Renewal subscribe(Subscriber s) {
            check();
            return inner.subscribe(s);
        }

        @Override
        public void unsubscribe(Subscriber s) {
            inner.unsubscribe(s);
        }

        private void check() {
            if (down) {
                throw new CatalogueUnavailableException("down");
            }
        }
    }

    static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }
}
