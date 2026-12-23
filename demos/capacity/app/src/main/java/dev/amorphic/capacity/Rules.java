package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/**
 * The governor's rules, the same for the disk and for memory.
 *
 * @param actWithin how many nights ahead it speaks up
 * @param keepFree  how much it keeps free, as a percentage
 * @param nights    how many of the latest nights a line is drawn through
 * @param atLeast   how many there must be before one is drawn
 */
record Rules(int actWithin, int keepFree, int nights, int atLeast) {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    static Rules read(Path file) {
        try {
            JsonNode n = YAML.readTree(file.toFile());
            return new Rules(number(n, "act-within"), number(n, "keep-free"), number(n.path("forecast"), "nights"),
                    number(n.path("forecast"), "at-least"));
        } catch (IOException e) {
            throw new UncheckedIOException("can't read the governor's rules in " + file, e);
        }
    }

    private static int number(JsonNode n, String field) {
        if (!n.path(field).isInt() || n.path(field).asInt() < 1) {
            throw new IllegalArgumentException("the governor's rules need '" + field + "', a whole number");
        }
        return n.path(field).asInt();
    }
}
