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
 * The catalogue as its own service (spec 05): {@code GET /catalogue} for a read, {@code POST /subscriptions} to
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
    public CatalogueCopy read() {
        CatalogueCopy copy = CatalogueJson.readCopy(send(HttpRequest.newBuilder(URI.create(url + "/catalogue")).GET()));
        if (!copy.address().equals(address)) {
            throw new CatalogueUnavailableException(url + " serves " + copy.address() + ", not " + address);
        }
        return copy;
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
