package dev.amorphic.front;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.amorphic.access.Handler;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A REST layer in front of any module, for callers that don't speak the envelope (spec 02, section 7). It is the other way
 * round from an {@link dev.amorphic.access.AdapterBinding}, which lets our callers use somebody else's web service.
 *
 * <p>It only changes how the module is asked. It doesn't check what is asked, because the module does that, and the answers
 * have to be the same as the module's own ({@link FrontCheck}).
 *
 * <p>An answer is a 200, and a refusal a 400 with the reason in {@code error}. A module that breaks is a 500, which can't be
 * mistaken for either. The caller isn't told how it broke, since that may show what is private.
 *
 * <p>One that is a program of its own also says that it is well, at {@code /health}, and who it is, at {@code /meta} (spec 03,
 * section 6), so that the inventory can follow it.
 *
 * <p><b>It opens a door.</b> Anybody who can reach it can ask, and nothing here checks who is calling.
 */
public final class RestFront implements Front {

    /** The most that may be sent, in bytes. */
    static final int MOST = 1_000_000;

    private static final String HEALTH = "/health";
    private static final String META = "/meta";
    private static final System.Logger LOG = System.getLogger(RestFront.class.getName());

    /** What is sent back. */
    private record Answer(int status, JsonNode body) {
        static Answer error(int status, String why) {
            return new Answer(status, Json.READER.createObjectNode().put("error", why));
        }
    }

    private final Handler module;
    private final RestForm form;
    private final String path;
    /** Who it is, to be read at /meta; null if it is only a part of the program it is in. */
    private final ObjectNode who;
    private final HttpServer server;
    private final ExecutorService each = Executors.newVirtualThreadPerTaskExecutor();

    private RestFront(Handler module, RestForm form, String path, ObjectNode who, HttpServer server) {
        this.module = module;
        this.form = form;
        this.path = path;
        this.who = who;
        this.server = server;
    }

    /**
     * Starts one.
     *
     * @param path where it is asked, such as {@code /larder}
     * @param at   the port, and who can reach it: a loopback address is for this computer only
     */
    public static RestFront start(Handler module, RestForm form, String path, InetSocketAddress at) {
        return start(module, form, path, at, null, List.of());
    }

    /**
     * Starts one that says who it is.
     *
     * @param who   the instance that this is
     * @param parts the instances inside it, such as the module
     */
    public static RestFront start(Handler module, RestForm form, String path, InetSocketAddress at, InstanceRef who,
            List<InstanceRef> parts) {
        Objects.requireNonNull(module, "a front needs a module behind it");
        if (path == null || !path.matches("(/[a-z0-9][a-z0-9-]*)+")) {
            throw new IllegalArgumentException("'" + path + "' isn't a path, such as /larder");
        }
        if (path.equals(HEALTH) || path.equals(META)) {
            throw new IllegalArgumentException(path + " is where it says how it is, so a module can't be asked there");
        }
        ObjectNode meta = who == null ? null : who.json();
        if (meta != null) {
            ArrayNode inside = meta.putArray("parts");
            parts.forEach(p -> inside.add(p.json()));
        }
        HttpServer server;
        try {
            server = HttpServer.create(at, 0);
        } catch (IOException e) {
            throw new IllegalStateException("nothing can be started at " + at + ": " + e.getMessage(), e);
        }
        RestFront front = new RestFront(module, form, path, meta, server);
        server.setExecutor(front.each);
        server.createContext("/", front::handle);
        server.start();
        return front;
    }

    @Override
    public URI url() {
        return URI.create("http://localhost:" + server.getAddress().getPort() + path);
    }

    private void handle(HttpExchange call) throws IOException {
        try (call) {
            Answer answer = answer(call);
            byte[] body = Json.READER.writeValueAsBytes(answer.body());
            call.getResponseHeaders().set("Content-Type", "application/json");
            // The same question may have another answer tomorrow, and the answer may be private.
            call.getResponseHeaders().set("Cache-Control", "no-store");
            boolean head = call.getRequestMethod().equals("HEAD");
            call.sendResponseHeaders(answer.status(), head ? -1 : body.length);
            if (!head) {
                call.getResponseBody().write(body);
            }
        }
    }

    private Answer answer(HttpExchange call) throws IOException {
        String asking = call.getRequestURI().getPath();
        if (who != null && (asking.equals(HEALTH) || asking.equals(META))) {
            return new Answer(200, asking.equals(META) ? who : Json.READER.createObjectNode().put("status", "UP"));
        }
        if (!asking.equals(path)) {
            return Answer.error(404, "there is nothing here: ask " + path);
        }
        if (!call.getRequestMethod().equals(form.method())) {
            call.getResponseHeaders().set("Allow", form.method());
            return Answer.error(405, "ask with " + form.method());
        }
        ObjectNode asked;
        try {
            if (form.asWebAddress()) {
                asked = form.asked(call.getRequestURI().getRawQuery());
            } else {
                byte[] body = call.getRequestBody().readNBytes(MOST + 1);
                if (body.length > MOST) {
                    return Answer.error(413, "that is too much: the most is " + MOST + " bytes");
                }
                asked = form.asked(body);
            }
        } catch (IllegalArgumentException e) {
            return Answer.error(400, e.getMessage());
        }
        try {
            Envelope reply = module.handle(Envelope.request(new Aspect(form.request(), asked)));
            return reply.errorReason().map(why -> Answer.error(400, why)).orElseGet(() -> new Answer(200, reply.primary().body()));
        } catch (RuntimeException | Error e) {
            LOG.log(System.Logger.Level.ERROR, "the module at " + path + " broke", e);
            return Answer.error(500, "it broke, and couldn't answer");
        }
    }

    @Override
    public void close() {
        server.stop(0);
        each.shutdownNow();
    }
}
