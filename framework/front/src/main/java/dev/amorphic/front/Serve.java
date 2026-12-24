package dev.amorphic.front;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.access.Handler;
import dev.amorphic.access.Starters;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.InstanceRef;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A program of its own: one module, with a REST layer in front of it. It is told what to run by whoever starts it, on its
 * standard input and not on its command line, since anybody on the computer can read a command line and a setting may be
 * private. It can only be reached from the same computer.
 */
public final class Serve {

    /**
     * What to run.
     *
     * @param who      the instance that this is, and what it was made from
     * @param part     the module, as an instance inside it
     * @param starts   the class that starts the module
     * @param settings what the module has to be given
     * @param request  the text of the schema of the module's request
     * @param path     where it is asked, such as {@code /larder}
     */
    public record What(InstanceRef who, InstanceRef part, String starts, Map<String, String> settings, Address asked,
            String request, String path, int port) {

        public What {
            settings = Map.copyOf(settings);
        }

        /** As it is sent. */
        public byte[] json() {
            var json = Json.READER.createObjectNode().put("starts", starts).put("asked", asked.toString()).put("request", request)
                    .put("path", path).put("port", port);
            json.set("who", who.json());
            json.set("part", part.json());
            json.set("settings", Json.READER.valueToTree(settings));
            return json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }

        static What read(InputStream from) throws IOException {
            JsonNode json = Json.READER.readTree(from);
            Map<String, String> settings = new LinkedHashMap<>();
            json.path("settings").properties().forEach(s -> settings.put(s.getKey(), s.getValue().asText()));
            return new What(InstanceRef.read(json.get("who")), InstanceRef.read(json.get("part")), json.path("starts").asText(),
                    settings, Address.parse(json.path("asked").asText()), json.path("request").asText(), json.path("path").asText(),
                    json.path("port").asInt());
        }
    }

    private Serve() {}

    public static void main(String[] args) throws IOException, InterruptedException {
        try {
            System.out.println("answering at " + start(What.read(System.in)).url());
        } catch (RuntimeException | LinkageError e) {
            // The last line is what whoever started it is told.
            e.printStackTrace(System.out);
            System.out.println(e.getMessage() == null ? e.toString() : e.getMessage());
            System.exit(1);
        }
        Thread.currentThread().join();
    }

    static RestFront start(What what) {
        Handler module = Starters.start(Starters.find(what.part().realises().toString(), what.starts(),
                Serve.class.getClassLoader()), what.settings());
        return RestFront.start(module, RestForm.of(what.asked(), what.request()), what.path(),
                new InetSocketAddress(InetAddress.getLoopbackAddress(), what.port()), what.who(), List.of(what.part()));
    }
}
