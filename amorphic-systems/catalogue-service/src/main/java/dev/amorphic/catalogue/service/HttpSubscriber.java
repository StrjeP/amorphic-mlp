package dev.amorphic.catalogue.service;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueJson;
import dev.amorphic.catalogue.Subscriber;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** A subscriber that is a URL: a change event is posted there as {@code {address, changeNumber}}. */
record HttpSubscriber(String id) implements Subscriber {

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
            .version(HttpClient.Version.HTTP_1_1).build();

    HttpSubscriber {
        URI uri = URI.create(id);
        if (!"http".equals(uri.getScheme()) && !"https".equals(uri.getScheme())) {
            throw new IllegalArgumentException("a subscriber is the URL to post change events to, not '" + id + "'");
        }
    }

    @Override
    public void changed(Address catalogue, String changeNumber, java.util.Set<Address> changed) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(id)).timeout(Duration.ofSeconds(2))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(CatalogueJson.event(catalogue, changeNumber, changed).toString())).build();
        try {
            HttpResponse<Void> r = HTTP.send(request, HttpResponse.BodyHandlers.discarding());
            if (r.statusCode() / 100 != 2) {
                throw new IllegalStateException(id + " answered " + r.statusCode());
            }
        } catch (IOException e) {
            throw new IllegalStateException(id + " can't be reached: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted", e);
        }
    }
}
