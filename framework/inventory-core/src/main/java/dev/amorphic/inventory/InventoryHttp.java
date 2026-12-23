package dev.amorphic.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;

/**
 * How a notice travels: {@code POST /inventory/notices} with {@code { planned: starting | stopping, version, where, by,
 * why }}. The app and the inventory service answer it in the same way.
 */
public final class InventoryHttp {

    public static final String NOTICES = "/inventory/notices";

    private InventoryHttp() {}

    /** An HTTP status and its body. */
    public record Reply(int status, Map<String, Object> body) {}

    /** Reads the notice in {@code body} and tells {@code inventory}: 200 once it is noted, 400 for no notice, else 503. */
    public static Reply tell(Inventory inventory, String body, Duration timeout) {
        Notice notice;
        try {
            notice = read(body);
        } catch (Exception e) {
            return new Reply(400, Map.of("error", "that isn't a notice: " + e.getMessage()));
        }
        return switch (inventory.tell(notice, timeout)) {
            case Inventory.Noted n -> new Reply(200, Map.of("noted", true));
            case Inventory.NotNoted n -> new Reply(503, Map.of("error", n.reason()));
        };
    }

    static Notice read(String body) throws Exception {
        JsonNode n = Json.MAPPER.readTree(body);
        String planned = n.path("planned").asText();
        Notice.Planned p = switch (planned) {
            case "starting" -> Notice.Planned.STARTING;
            case "stopping" -> Notice.Planned.STOPPING;
            default -> throw new IllegalArgumentException("what is planned is 'starting' or 'stopping', not '" + planned + "'");
        };
        return new Notice(p, Address.parse(n.path("version").asText()), n.path("where").asText(null),
                n.path("by").asText(null), n.path("why").asText(null));
    }

    static String write(Notice notice) {
        ObjectNode n = Json.MAPPER.createObjectNode()
                .put("planned", notice.planned().name().toLowerCase(Locale.ROOT))
                .put("version", notice.version().toString()).put("where", notice.where());
        if (notice.by() != null) {
            n.put("by", notice.by());
        }
        if (notice.why() != null) {
            n.put("why", notice.why());
        }
        return n.toString();
    }
}
