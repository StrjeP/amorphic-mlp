package dev.amorphic.front;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;
import java.util.stream.Collectors;

/**
 * How one kind of request is asked over REST. It is worked out from the request's schema, so nobody writes it for each
 * module: if the request is only pieces of text, it is a web address ({@code GET /larder?shelf=top}). Otherwise it is sent as
 * a body ({@code POST}).
 *
 * @param request      the schema of the request
 * @param asWebAddress whether everything that is asked fits in a web address
 * @param names        the names of what can be asked, as far as the schema says
 */
public record RestForm(Address request, boolean asWebAddress, List<String> names) {

    public RestForm {
        names = List.copyOf(names);
    }

    /** Where a module is asked: {@code /larder} for {@code pkg:kitchen/larder}. */
    public static String path(Address module) {
        return "/" + module.name().substring(module.name().lastIndexOf('/') + 1);
    }

    /** How to call it at {@code path}, as a catalogue entry says it ({@code access}). The answer is given as it comes. */
    public ObjectNode access(String path) {
        ObjectNode adapter = Json.READER.createObjectNode().put("method", method()).put("path", path);
        if (asWebAddress) {
            ObjectNode query = adapter.putObject("query");
            names.forEach(n -> query.put(n, n));
        }
        ObjectNode access = Json.READER.createObjectNode().put("via", "adapter");
        access.set("adapter", adapter);
        return access;
    }

    /** How to call it at {@code path}, in words: {@code GET /larder?shelf=...}. */
    public String inWords(String path) {
        return method() + " " + path + (asWebAddress && !names.isEmpty() ? names.stream().map(n -> n + "=...")
                .collect(Collectors.joining("&", "?", "")) : "");
    }

    /** The form of a request that follows {@code schema}, a JSON Schema. */
    public static RestForm of(Address request, String schema) {
        JsonNode read;
        try {
            read = Json.READER.readTree(schema);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(request + " can't be read: " + e.getOriginalMessage(), e);
        }
        if (!read.path("type").asText().equals("object")) {
            throw new IllegalArgumentException(request + " isn't a request with named parts, so it can't be asked over REST");
        }
        JsonNode parts = read.get("properties");
        boolean text = parts != null;
        for (JsonNode part : read.path("properties")) {
            text &= part.path("type").asText().equals("string");
        }
        List<String> names = new ArrayList<>();
        read.path("properties").fieldNames().forEachRemaining(names::add);
        return new RestForm(request, text, names);
    }

    /** {@code GET} or {@code POST}. */
    public String method() {
        return asWebAddress ? "GET" : "POST";
    }

    /** What is asked, from the part of a web address after its question mark; null if there is none. */
    ObjectNode asked(String query) {
        ObjectNode asked = Json.READER.createObjectNode();
        if (query == null || query.isEmpty()) {
            return asked;
        }
        for (String one : query.split("&", -1)) {
            String[] pair = one.split("=", 2);
            String name = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
            if (pair.length < 2 || name.isEmpty()) {
                throw new IllegalArgumentException("'" + one + "' isn't a name and a value, such as shelf=top");
            }
            if (asked.has(name)) {
                throw new IllegalArgumentException(name + " is given twice");
            }
            asked.put(name, URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
        }
        return asked;
    }

    /** What is asked, from a body. */
    ObjectNode asked(byte[] body) {
        try {
            if (Json.READER.readTree(body) instanceof ObjectNode asked) {
                return asked;
            }
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("what was sent isn't JSON", e);
        }
        throw new IllegalArgumentException("what was sent isn't a JSON object");
    }

    /** {@code asked}, ready to send to whatever answers at {@code url}. */
    HttpRequest.Builder ask(URI url, JsonNode asked) {
        if (!asWebAddress) {
            return HttpRequest.newBuilder(url).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(asked.toString()));
        }
        StringJoiner query = new StringJoiner("&", "?", "").setEmptyValue("");
        asked.properties().forEach(p -> {
            if (!p.getValue().isTextual()) {
                throw new IllegalArgumentException("a question asks for " + p.getKey() + " " + p.getValue()
                        + ", which isn't text, as " + request + " says it is (does it need quotes?)");
            }
            query.add(URLEncoder.encode(p.getKey(), StandardCharsets.UTF_8) + "="
                    + URLEncoder.encode(p.getValue().asText(), StandardCharsets.UTF_8));
        });
        return HttpRequest.newBuilder(URI.create(url + query.toString())).GET();
    }
}
