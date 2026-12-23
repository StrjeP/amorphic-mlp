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
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Serving the catalogue, lookups, the reader's cache, and change events (spec 05). Neutral examples only. */
class CatalogueServingTest {

    static final Address CATALOGUE = Address.parse("pkg:amorphic/catalogue@0.1?lang=java");

    static final String ONE = """
            changes:
              - entry: pkg:amorphic/greeter
                about: { kind: capability, description: Says hello. }
              - entry: pkg:amorphic/greeter@1.0?lang=java
                placement: { locations: [local] }
              - entry: pkg:schema/greeting-request@1.0
                content: { file: schemas/greeting-request-1.0.json }
            """;

    static final String ADD_1_1 = """
              - entry: pkg:amorphic/greeter@1.1?lang=java
                placement: { locations: [local] }
            """;

    static final String TWO = ONE + ADD_1_1;

    @TempDir
    Path dir;
    Path store;
    final TestClock clock = new TestClock();
    final List<String> events = new ArrayList<>();

    static final Address GREETER = Address.parse("pkg:amorphic/greeter@1.*");
    static final Address GREETER_1_0 = Address.parse("pkg:amorphic/greeter@1.0?lang=java");
    static final Address GREETER_1_1 = Address.parse("pkg:amorphic/greeter@1.1?lang=java");
    static final Address REQUEST = Address.parse("pkg:schema/greeting-request@1.0");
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
            public void changed(Address c, String version, Set<Address> changed) {
                events.add(id + " " + version + " " + changed);
            }
        };
    }

    static List<Address> versions(Answer a) {
        return a.entries().versions("greeter").stream().map(Catalogue.Version::address).toList();
    }

    @Test
    void aLookupAnswersWithTheEntriesItMatchesTheChoiceAndTheVersion() {
        Answer a = catalogue.lookup(Lookup.of(GREETER));
        assertThat(a.catalogue()).isEqualTo(CATALOGUE);
        assertThat(a.changeNumber()).isEqualTo("3").isEqualTo(catalogue.current().changeNumber());
        assertThat(versions(a)).containsExactly(GREETER_1_0);
        assertThat(a.chosen()).isEqualTo(GREETER_1_0);
        assertThat(a.entries().schemas()).isEmpty();
        assertThat(a.entries().capabilities().get("greeter").description()).isEqualTo("Says hello.");

        assertThat(catalogue.schema(REQUEST).chosen().orElseThrow().text()).contains("a greeting request");
        Answer none = catalogue.lookup(Lookup.of(Address.parse("pkg:amorphic/greeter@2.*")));
        assertThat(none.chosen()).isNull();
        assertThat(none.noMatch()).contains("nothing matches pkg:amorphic/greeter@2.*");
        // The version is the number of the log's last change.
        assertThat(CatalogueLog.read(store).changeNumber()).isEqualTo(a.changeNumber());
    }

    @Test
    void aToolingLookupSeesEverythingAndChoosesNothing() throws IOException {
        Files.writeString(store, TWO + "    visibility: { stage: shadow }\n");
        catalogue.check();
        assertThat(versions(catalogue.lookup(Lookup.of(GREETER)))).containsExactly(GREETER_1_0);
        Answer tooling = catalogue.lookup(Lookup.tooling(GREETER));
        assertThat(versions(tooling)).containsExactly(GREETER_1_0, GREETER_1_1);
        assertThat(tooling.chosen()).isNull();
        assertThat(catalogue.entry(GREETER_1_1)).isPresent();
    }

    @Test
    void theListingIsTheCapabilitiesWithTheTemplatesAndThePolicyIsTheCatalogueAboutItself() {
        CatalogueCopy listing = catalogue.listing();
        assertThat(listing.changeNumber()).isEqualTo(catalogue.current().changeNumber());
        assertThat(listing.catalogue().versions("greeter")).hasSize(1);
        assertThat(listing.catalogue().schemas()).isEmpty();
        assertThat(listing.entries()).extracting(Entry::address)
                .containsExactly(Address.parse("pkg:template/container-service"), Address.parse("pkg:template/app-module"),
                        Address.parse("pkg:amorphic/greeter"), GREETER_1_0);
        assertThat(catalogue.policy().acceptUndeclared()).isFalse();
    }

    @Test
    void theWireFormsReadBackToTheSameAnswers() {
        Answer a = catalogue.lookup(Lookup.of(REQUEST, "reader", dev.amorphic.addressing.Visibility.Use.SHADOW));
        Answer back = CatalogueJson.readAnswer(CatalogueJson.answer(a).toString());
        assertThat(back.asked()).isEqualTo(a.asked());
        assertThat(back.changeNumber()).isEqualTo(a.changeNumber());
        assertThat(back.chosen()).isEqualTo(REQUEST);
        assertThat(back.schema().chosen().orElseThrow().text()).contains("a greeting request");

        CatalogueCopy listing = CatalogueJson.readListing(CatalogueJson.listing(catalogue.listing()).toString());
        assertThat(listing.changeNumber()).isEqualTo(a.changeNumber());
        assertThat(CatalogueJson.readPolicy(CatalogueJson.policy(catalogue.policy()).toString()))
                .isEqualTo(catalogue.policy());
        assertThat(CatalogueJson.changed(CatalogueJson.event(CATALOGUE, "v", Set.of(GREETER_1_1))))
                .containsExactly(GREETER_1_1);
        assertThat(CatalogueJson.changed(CatalogueJson.event(CATALOGUE, "v", null))).isNull();
    }

    @Test
    void anEditThatAddsIsServedAndAnnouncedNamingWhatChanged() throws IOException {
        catalogue.subscribe(recording("a"));
        String before = catalogue.current().changeNumber();
        assertThat(catalogue.check()).isFalse();

        Files.writeString(store, TWO);
        assertThat(catalogue.check()).isTrue();

        String after = catalogue.current().changeNumber();
        assertThat(after).isNotEqualTo(before);
        assertThat(versions(catalogue.lookup(Lookup.of(GREETER)))).hasSize(2);
        assertThat(events).containsExactly("a " + after + " [" + GREETER_1_1 + "]");
        assertThat(catalogue.health().problem()).isNull();
    }

    @Test
    void anEventNamesEveryVersionOfACapabilityWhoseDescriptionChangedAndTheCatalogueForItsPolicy() throws IOException {
        Files.writeString(store, TWO);
        catalogue.check();
        catalogue.subscribe(recording("a"));
        Files.writeString(store, TWO + """
                  - entry: pkg:amorphic/greeter
                    about: { kind: capability, description: "Says hello, kindly." }
                  - policy: { accept-undeclared: true }
                """);
        catalogue.check();
        assertThat(events).singleElement().asString().isEqualTo("a 6 [pkg:amorphic/greeter, " + GREETER_1_0 + ", "
                + GREETER_1_1 + ", " + CATALOGUE + "]");
        assertThat(catalogue.policy().acceptUndeclared()).isTrue();
        assertThat(catalogue.listing().catalogue().capabilities().get("greeter").description())
                .isEqualTo("Says hello, kindly.");
    }

    @Test
    void withdrawingIsTheLogicalDeleteAndIsAllowed() throws IOException {
        Files.writeString(store, ONE + """
                  - entry: pkg:amorphic/greeter@1.0?lang=java
                    note: superseded
                    lifecycle: { withdrawn: replaced }
                """);
        assertThat(catalogue.check()).isTrue();
        Catalogue.Version v = catalogue.entry(GREETER_1_0).orElseThrow();
        assertThat(v.isWithdrawn()).isTrue();
        assertThat(v.allows("local")).isTrue(); // the aspects the change didn't name are kept
    }

    @Test
    void anEditToAnEarlierChangeIsRefused() throws IOException {
        catalogue.subscribe(recording("a"));
        Files.writeString(store, ONE.replace("Says hello.", "Says hi.") + ADD_1_1);
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.current().changeNumber()).isEqualTo("3");
        assertThat(catalogue.health().problem()).contains("change 1 is not as it was").contains("append only");
        assertThat(events).isEmpty();
    }

    @Test
    void anEditThatRemovesAnAddressIsRefusedUntilPutRight() throws IOException {
        Files.writeString(store, TWO);
        catalogue.check();
        String served = catalogue.current().changeNumber();
        catalogue.subscribe(recording("a"));

        Files.writeString(store, ONE);
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.current().changeNumber()).isEqualTo(served);
        assertThat(events).isEmpty();
        assertThat(catalogue.health().problem()).contains("removes change 4").contains("append only");

        Files.writeString(store, TWO);
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.health().problem()).isNull();
    }

    @Test
    void anEditThatCannotBeReadIsRefused() throws IOException {
        String served = catalogue.current().changeNumber();
        Files.writeString(store, "changes: [ nope");
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.current().changeNumber()).isEqualTo(served);
        assertThat(catalogue.health().problem()).contains("can't be read");
    }

    @Test
    void aLookupMayAskForSomeAspectsAndTheChoiceIsMadeOnTheWholeEntry() throws IOException {
        Files.writeString(store, TWO + """
                  - entry: pkg:amorphic/greeter@1.1?lang=java
                    visibility: { stage: shadow }
                """);
        catalogue.check();
        Answer a = catalogue.lookup(Lookup.of(GREETER).only(Aspects.PLACEMENT));
        // 1.1 is shadow only, though the visibility aspect wasn't asked for: it isn't chosen, nor seen, to serve.
        assertThat(a.chosen()).isEqualTo(GREETER_1_0);
        assertThat(a.wire()).extracting(Entry::address).containsExactly(Address.parse("pkg:amorphic/greeter"), GREETER_1_0);
        assertThat(a.wire()).allSatisfy(e -> assertThat(e.aspects().keySet()).isSubsetOf(Aspects.PLACEMENT));
        assertThat(a.entries().capabilities().get("greeter").kind()).isNull(); // about wasn't asked for

        Answer back = CatalogueJson.readAnswer(CatalogueJson.answer(a).toString());
        assertThat(back.asked().aspects()).containsExactly(Aspects.PLACEMENT);
        assertThat(back.wire()).isEqualTo(a.wire());
        assertThat(CatalogueJson.entry(a.wire().get(1)).toString()).isEqualTo("""
                {"address":"pkg:amorphic/greeter@1.0?lang=java","aspects":{"placement":{"schema":\
                "pkg:schema/catalogue-placement@1.0","body":{"locations":["local"]}}}}""");
        assertThatThrownBy(() -> Lookup.of(GREETER).only("Colour")).hasMessageContaining("'Colour' is not an aspect name");
        // An aspect the catalogue has none of simply comes back empty.
        assertThat(catalogue.lookup(Lookup.of(GREETER).only("colour")).wire())
                .allSatisfy(e -> assertThat(e.aspects()).isEmpty());
    }

    @Test
    void aChangeThatBreaksTheLogsRulesIsRefused() throws IOException {
        Files.writeString(store, ONE + """
                  - entry: pkg:amorphic/waver@1.0?lang=java
                    placement: { locations: [local] }
                """);
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.health().problem()).contains("change 4").contains("add the capability pkg:amorphic/waver"
                + " before its versions");

        Files.writeString(store, ONE + """
                  - entry: pkg:amorphic/greeter@1.0?lang=java
                    recipe: { steps: [] }
                """);
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.health().problem()).contains("a version has no aspect 'recipe'");

        Files.writeString(dir.resolve("schemas/other.json"), "{}");
        Files.writeString(store, ONE + """
                  - entry: pkg:schema/greeting-request@1.0
                    content: { file: schemas/other.json }
                """);
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.health().problem()).contains("changes the content of pkg:schema/greeting-request@1.0");
        assertThat(catalogue.current().changeNumber()).isEqualTo("3");
    }

    @Test
    void aSchemaFileEditedInPlaceIsRefusedUntilPutBack() throws IOException {
        Path file = dir.resolve("schemas/greeting-request-1.0.json");
        String was = Files.readString(file);
        Files.writeString(file, "{\"title\":\"something else\"}");
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.health().problem()).contains("the file of schema pkg:schema/greeting-request@1.0")
                .contains("publish a new version");
        assertThat(catalogue.schema(REQUEST).chosen().orElseThrow().text()).contains("a greeting request");

        Files.writeString(file, was);
        assertThat(catalogue.check()).isFalse();
        assertThat(catalogue.health().problem()).isNull();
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
    void theCacheAsksOnceAndKeepsTheAnswer() {
        CountingSource source = new CountingSource(catalogue);
        CatalogueCache cache = new CatalogueCache("reader", source, clock);
        assertThat(source.asked).containsExactly("policy", "listing");

        cache.lookup(Lookup.of(GREETER));
        cache.lookup(Lookup.of(GREETER));
        cache.listing();
        cache.policy();
        cache.renew();
        cache.changed(CATALOGUE, cache.status().changeNumber(), Set.of(GREETER_1_1));
        assertThat(source.asked).containsExactly("policy", "listing", GREETER + " for anyone to serve");
        assertThat(cache.status().answers()).isEqualTo(3);
    }

    @Test
    void anEventMarksOnlyTheAnswersItTouchesWhichAreAskedAgainWhenNextWanted() throws IOException {
        CountingSource source = new CountingSource(catalogue);
        CatalogueCache cache = new CatalogueCache("reader", source, clock);
        cache.lookup(Lookup.of(GREETER));
        cache.lookup(Lookup.of(REQUEST));
        source.asked.clear();

        // 1.1 is added: the range 1.* would now include it, the schema is untouched.
        Files.writeString(store, TWO);
        catalogue.check();
        assertThat(source.asked).isEmpty(); // nothing is asked until it is wanted
        assertThat(cache.status().changeNumber()).isEqualTo(catalogue.current().changeNumber());

        assertThat(cache.lookup(Lookup.of(GREETER)).chosen()).isEqualTo(GREETER_1_1);
        cache.lookup(Lookup.of(REQUEST));
        cache.policy();
        assertThat(source.asked).containsExactly(GREETER + " for anyone to serve", "policy");
    }

    @Test
    void aMissedEventIsPutRightAtTheNextRenewal() throws IOException {
        CatalogueCache cache = new CatalogueCache("reader", catalogue, clock);
        assertThat(cache.lookup(Lookup.of(GREETER)).chosen()).isEqualTo(GREETER_1_0);
        catalogue.unsubscribe(cache); // as if the catalogue restarted and forgot its subscribers
        Files.writeString(store, TWO);
        catalogue.check();
        assertThat(cache.lookup(Lookup.of(GREETER)).chosen()).isEqualTo(GREETER_1_0);

        cache.renew();
        assertThat(cache.lookup(Lookup.of(GREETER)).chosen()).isEqualTo(GREETER_1_1);
    }

    @Test
    void aCatalogueThatCannotBeReachedLeavesTheAnswersHeldAndTheCacheStale() throws IOException {
        CountingSource source = new CountingSource(catalogue);
        CatalogueCache cache = new CatalogueCache("reader", source, clock);
        cache.lookup(Lookup.of(GREETER));
        String version = cache.status().changeNumber();

        source.down = true;
        clock.advance(Duration.ofSeconds(5));
        cache.renew();
        assertThat(cache.status().changeNumber()).isEqualTo(version);
        assertThat(cache.status().stale()).isTrue();
        assertThat(cache.status().staleSince()).isEqualTo(clock.instant());
        assertThat(cache.status().error()).contains("down");

        // An answer held is served as it was, even once marked; one never given fails.
        cache.refresh();
        assertThat(cache.lookup(Lookup.of(GREETER)).chosen()).isEqualTo(GREETER_1_0);
        assertThatThrownBy(() -> cache.lookup(Lookup.of(REQUEST))).isInstanceOf(CatalogueUnavailableException.class);

        source.down = false;
        cache.renew();
        assertThat(cache.status().stale()).isFalse();
    }

    @Test
    void theCacheReportsTheProblemTheCatalogueReports() throws IOException {
        CatalogueCache cache = new CatalogueCache("reader", catalogue, clock);
        Files.writeString(store, "changes: [ nope");
        catalogue.check();
        cache.renew();
        assertThat(cache.status().problem()).contains("can't be read");
    }

    @Test
    void movingIsAskedFirstSoAPlaceThatDoesNotAnswerChangesNothing() {
        CatalogueCache cache = new CatalogueCache("reader", catalogue, clock);
        cache.lookup(Lookup.of(GREETER));
        CountingSource elsewhere = new CountingSource(catalogue);
        elsewhere.where = "somewhere else";
        elsewhere.down = true;
        assertThatThrownBy(() -> cache.prepare(elsewhere)).isInstanceOf(CatalogueUnavailableException.class);
        assertThat(cache.source()).isSameAs(catalogue);

        elsewhere.down = false;
        cache.commit(cache.prepare(elsewhere));
        assertThat(cache.source()).isSameAs(elsewhere);
        assertThat(cache.status().where()).isEqualTo("somewhere else");
        assertThat(cache.status().answers()).isEqualTo(3); // the new place's listing, policy and the lookup asked again
        assertThat(elsewhere.asked).containsExactly("policy", "listing", GREETER + " for anyone to serve");
        assertThat(catalogue.subscribers()).containsExactly("reader"); // through the counting source, same id
    }

    @Test
    void aRemoteCatalogueAnswersAndSubscribesOverHttp() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/lookup", x -> {
            java.util.Map<String, String> q = new java.util.HashMap<>();
            for (String kv : x.getRequestURI().getRawQuery().split("&")) {
                String[] p = kv.split("=", 2);
                q.put(p[0], java.net.URLDecoder.decode(p[1], StandardCharsets.UTF_8));
            }
            Lookup l = CatalogueJson.lookup(q.get("address"), q.get("caller"), q.get("use"),
                    Boolean.parseBoolean(q.get("tooling")), q.get("aspects"));
            reply(x, CatalogueJson.answer(catalogue.lookup(l)).toString());
        });
        server.createContext("/listing", x -> reply(x, CatalogueJson.listing(catalogue.listing()).toString()));
        server.createContext("/policy", x -> reply(x, CatalogueJson.policy(catalogue.policy()).toString()));
        server.createContext("/subscriptions", x -> {
            String id = CatalogueJson.parse(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8))
                    .path("subscriber").asText();
            reply(x, CatalogueJson.renewal(CATALOGUE, catalogue.subscribe(recording(id))).toString());
        });
        server.start();
        try {
            String url = "http://localhost:" + server.getAddress().getPort();
            RemoteCatalogue remote = new RemoteCatalogue(CATALOGUE, url);
            CatalogueCache cache = new CatalogueCache("http://reader/events", remote, clock);
            assertThat(cache.status().changeNumber()).isEqualTo(catalogue.current().changeNumber());
            assertThat(cache.status().where()).isEqualTo("remote at " + url);
            assertThat(catalogue.subscribers()).containsExactly("http://reader/events");
            assertThat(cache.lookup(Lookup.of(GREETER, "a reader", dev.amorphic.addressing.Visibility.Use.CANARY))
                    .chosen()).isEqualTo(GREETER_1_0);
            assertThat(cache.entry(GREETER_1_0)).isPresent();
            assertThat(cache.lookup(Lookup.tooling(GREETER_1_0, Aspects.PLACEMENT)).wire()).last()
                    .satisfies(e -> assertThat(e.aspects()).containsOnlyKeys(Aspects.PLACEMENT));
            assertThat(cache.schema(REQUEST).chosen().orElseThrow().text()).contains("a greeting request");

            assertThatThrownBy(() -> new RemoteCatalogue(Address.parse("pkg:amorphic/catalogue@9.9?lang=java"), url)
                    .listing()).hasMessageContaining("not pkg:amorphic/catalogue@9.9");
        } finally {
            server.stop(0);
        }
        assertThatThrownBy(() -> new RemoteCatalogue(CATALOGUE, "http://localhost:1").policy())
                .isInstanceOf(CatalogueUnavailableException.class).hasMessageContaining("can't be reached");
    }

    static void reply(com.sun.net.httpserver.HttpExchange x, String text) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        x.sendResponseHeaders(200, body.length);
        x.getResponseBody().write(body);
        x.close();
    }

    /** Passes through to a catalogue, noting what is asked; can be made to fail as if it couldn't be reached. */
    static final class CountingSource implements CatalogueSource {
        final FileCatalogue inner;
        final List<String> asked = new ArrayList<>();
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
        public Answer lookup(Lookup lookup) {
            check();
            asked.add(lookup.toString());
            return inner.lookup(lookup);
        }

        @Override
        public CatalogueCopy listing() {
            check();
            asked.add("listing");
            return inner.listing();
        }

        @Override
        public Policy policy() {
            check();
            asked.add("policy");
            return inner.policy();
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
