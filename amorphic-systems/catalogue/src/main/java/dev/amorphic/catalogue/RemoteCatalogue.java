package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * The catalogue as its own service (spec 05): {@code GET /lookup}, {@code GET /listing} and {@code GET /policy} to
 * ask, {@code POST /subscriptions} to
 * subscribe or renew, {@code DELETE /subscriptions?subscriber=} to stop. Change events are posted to the subscriber's
 * id, which is a URL.
 */
public final class RemoteCatalogue implements CatalogueSource {

    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private final Address address;
    private final String url;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT)
            .version(HttpClient.Version.HTTP_1_1).build();

    public RemoteCatalogue(Address address, String url) {
        this.address = address;
        this.url = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    @Override
    public Address address() {
        return address;
    }

    public String url() {
        return url;
    }

    @Override
    public String describe() {
        return "remote at " + url;
    }

    @Override
    public Answer lookup(Lookup lookup) {
        StringBuilder q = new StringBuilder("/lookup?address=").append(encode(lookup.address().toString()));
        if (lookup.tooling()) {
            q.append("&tooling=true");
        } else {
            if (lookup.caller() != null) {
                q.append("&caller=").append(encode(lookup.caller()));
            }
            q.append("&use=").append(lookup.use().name().toLowerCase(java.util.Locale.ROOT));
        }
        if (!lookup.aspects().isEmpty()) {
            q.append("&aspects=").append(encode(String.join(",", new java.util.TreeSet<>(lookup.aspects()))));
        }
        Answer answer = CatalogueJson.readAnswer(get(q.toString()));
        return mine(answer.catalogue(), answer);
    }

    @Override
    public CatalogueCopy listing() {
        CatalogueCopy listing = CatalogueJson.readListing(get("/listing"));
        return mine(listing.address(), listing);
    }

    @Override
    public Policy policy() {
        Policy p = CatalogueJson.readPolicy(get("/policy"));
        return mine(p.catalogue(), p);
    }

    private <T> T mine(Address served, T answer) {
        if (!served.equals(address)) {
            throw new CatalogueUnavailableException(url + " serves " + served + ", not " + address);
        }
        return answer;
    }

    private String get(String pathAndQuery) {
        return send(HttpRequest.newBuilder(URI.create(url + pathAndQuery)).GET());
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    @Override
    public Renewal subscribe(Subscriber subscriber) {
        String body = CatalogueJson.subscription(subscriber.id()).toString();
        return CatalogueJson.readRenewal(send(HttpRequest.newBuilder(URI.create(url + "/subscriptions"))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body))));
    }

    @Override
    public void unsubscribe(Subscriber subscriber) {
        try {
            send(HttpRequest.newBuilder(URI.create(url + "/subscriptions?subscriber="
                    + URLEncoder.encode(subscriber.id(), StandardCharsets.UTF_8))).DELETE());
        } catch (CatalogueUnavailableException e) {
            // Best effort: the lease runs out anyway.
        }
    }

    /** {@code POST /changes}: the catalogue service appends it if it takes changes from {@code writer} (section 42). */
    @Override
    public FileCatalogue.Appended append(String writer, Address entry,
            java.util.Map<String, com.fasterxml.jackson.databind.JsonNode> aspects, String note) {
        String body = CatalogueJson.change(writer, entry, aspects, note).toString();
        try {
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(url + "/changes")).timeout(TIMEOUT)
                    .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.ofString());
            // 409 is a refusal, with its reason; anything else unexpected is the catalogue failing to answer.
            if (r.statusCode() == 200 || r.statusCode() == 409) {
                return CatalogueJson.readAppended(r.body());
            }
            return new FileCatalogue.Refused("the catalogue at " + url + " answered " + r.statusCode());
        } catch (IOException e) {
            return new FileCatalogue.Refused("the catalogue at " + url + " can't be reached: " + why(e));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new FileCatalogue.Refused("interrupted reaching the catalogue at " + url);
        }
    }

    private static String why(IOException e) {
        if (e instanceof java.net.ConnectException) {
            return "connection refused or host not found";
        }
        if (e instanceof java.net.http.HttpTimeoutException) {
            return "no answer within " + TIMEOUT.toSeconds() + "s";
        }
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }

    private String send(HttpRequest.Builder request) {
        try {
            HttpResponse<String> r = http.send(request.timeout(TIMEOUT).build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 != 2) {
                throw new CatalogueUnavailableException("the catalogue at " + url + " answered " + r.statusCode());
            }
            return r.body();
        } catch (IOException e) {
            throw new CatalogueUnavailableException("the catalogue at " + url + " can't be reached: " + why(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CatalogueUnavailableException("interrupted reaching the catalogue at " + url, e);
        }
    }
}
