package dev.amorphic.docker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import java.util.List;

/**
 * Puts what Docker said into an order that a lens can be written for. It decides nothing about who may see what: all of it
 * is still here, and only the lens lets anything out.
 *
 * <p>A lens can't list the names of the networks, or read a label whose name has dots in it, and it has to name whatever it
 * leaves out. So each fact that it may show is given a name of its own, and is <b>moved</b> there. What is private is
 * moved together under one name, and everything else goes to {@code rest}.
 */
final class Sorted {

    /** The label that says which instance a container is. Nothing else about it does. */
    static final String LABEL = "dev.amorphic.instance";

    private Sorted() {}

    static ObjectNode computer(JsonNode said, List<JsonNode> networks) {
        ObjectNode from = said.deepCopy();
        ObjectNode to = object();
        to.set("identity", take(from, "ID"));
        to.set("memory", take(from, "MemTotal"));
        to.set("processors", take(from, "NCPU"));
        ArrayNode names = to.putArray("networks");
        networks.forEach(n -> names.add(n.path("Name").asText()));
        ObjectNode rest = to.putObject("rest");
        rest.set("computer", from);
        rest.putArray("networks").addAll(networks);
        return to;
    }

    /**
     * @param image what Docker said of the image it was made from, or null if that has gone
     * @param use   what it is using now, or null if it isn't running
     */
    static ObjectNode container(JsonNode said, JsonNode image, JsonNode use) {
        ObjectNode from = said.deepCopy();
        ObjectNode to = object();
        to.set("id", take(from, "Id"));
        // Docker writes a name with a / in front of it, everywhere but where people see it.
        JsonNode name = take(from, "Name");
        to.set("name", name.isTextual() ? TextNode.valueOf(name.asText().replaceFirst("^/", "")) : name);
        to.set("instance", take(from, "Config", "Labels", LABEL));
        to.set("running", take(from, "State", "Running"));
        ArrayNode networks = to.putArray("networks");
        from.path("NetworkSettings").path("Networks").fieldNames().forEachRemaining(networks::add);

        to.set("image", take(from, "Image"));
        to.set("image-named", take(from, "Config", "Image"));
        ArrayNode fetched = to.putArray("image-fetched-as");
        if (image != null) {
            // Each is written name@fingerprint, and the name isn't needed.
            image.path("RepoDigests").forEach(d -> fetched.add(d.asText().substring(d.asText().indexOf('@') + 1)));
        }

        to.set("memory-allowed", take(from, "HostConfig", "Memory"));
        to.set("processors-allowed", take(from, "HostConfig", "NanoCpus"));
        to.set("processor-time", take(from, "HostConfig", "CpuQuota"));
        to.set("processor-period", take(from, "HostConfig", "CpuPeriod"));
        to.set("processors-named", take(from, "HostConfig", "CpusetCpus"));
        ObjectNode using = use == null ? object() : use.deepCopy();
        to.set("memory-used", take(using, "MemUsage"));
        to.set("processors-used", take(using, "CPUPerc"));

        to.set("settings", take(from, "Config", "Env"));
        ObjectNode command = to.putObject("command");
        command.set("path", take(from, "Path"));
        command.set("args", take(from, "Args"));
        command.set("cmd", take(from, "Config", "Cmd"));
        command.set("entrypoint", take(from, "Config", "Entrypoint"));
        command.set("healthcheck", take(from, "Config", "Healthcheck"));
        to.set("labels", take(from, "Config", "Labels"));
        ObjectNode files = to.putObject("files");
        files.set("mounts", take(from, "Mounts"));
        files.set("binds", take(from, "HostConfig", "Binds"));
        ObjectNode rest = to.putObject("rest");
        rest.set("container", from);
        rest.set("image", image);
        rest.set("use", using);
        return to;
    }

    /** Takes what is at {@code path} out of {@code from}; null, which a lens reads as not recorded, if nothing is. */
    private static JsonNode take(ObjectNode from, String... path) {
        JsonNode at = from;
        for (int i = 0; i < path.length - 1; i++) {
            at = at.path(path[i]);
        }
        JsonNode taken = at instanceof ObjectNode o ? o.remove(path[path.length - 1]) : null;
        return taken == null ? JsonNodeFactory.instance.nullNode() : taken;
    }

    private static ObjectNode object() {
        return JsonNodeFactory.instance.objectNode();
    }
}
