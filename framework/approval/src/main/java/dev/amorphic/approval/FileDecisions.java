package dev.amorphic.approval;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import dev.amorphic.addressing.Address;
import dev.amorphic.records.JsonLines;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

/**
 * A decision log kept as JSON lines. A line written in this shape says {@link Decision#SCHEMA}; a line without it was
 * written before, and is read by the demo's own reader for those lines, so old records still read.
 *
 * <p>The file is read afresh each time, since more than one process may write it (the pricing demo's app and its
 * governor service do).
 */
public final class FileDecisions implements Decisions {

    private static final ObjectMapper JSON = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .addModule(new SimpleModule()
                    .addSerializer(Address.class, new JsonSerializer<>() {
                        @Override
                        public void serialize(Address a, JsonGenerator out, SerializerProvider p) throws IOException {
                            out.writeString(a.toString());
                        }
                    })
                    .addDeserializer(Address.class, new JsonDeserializer<>() {
                        @Override
                        public Address deserialize(JsonParser in, DeserializationContext c) throws IOException {
                            return Address.parse(in.getValueAsString());
                        }
                    }))
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    private final Path file;
    private final Function<JsonNode, Decision> older;

    /**
     * @param file  where the decisions are kept
     * @param older reads a line written before {@link Decision#SCHEMA}; null if there are none to read
     */
    public FileDecisions(Path file, Function<JsonNode, Decision> older) {
        this.file = file;
        this.older = older;
        all();
    }

    /** A decision log with no lines from before. */
    public FileDecisions(Path file) {
        this(file, null);
    }

    @Override
    public synchronized void add(Decision decision) {
        if (!Decision.SCHEMA.equals(decision.schema())) {
            throw new IllegalArgumentException("a decision is written as " + Decision.SCHEMA + ", not "
                    + decision.schema());
        }
        JsonLines.append(file, JSON.valueToTree(decision));
    }

    @Override
    public synchronized List<Decision> all() {
        List<JsonNode> held = new JsonLines<>(file, JsonNode.class).all();
        return java.util.stream.IntStream.range(0, held.size()).mapToObj(i -> read(held.get(i), i + 1)).toList();
    }

    private Decision read(JsonNode line, int number) {
        if (Decision.SCHEMA.equals(line.path("schema").asText(null))) {
            try {
                return JSON.treeToValue(line, Decision.class);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("cannot read decision " + number + " in " + file + ": "
                        + e.getOriginalMessage(), e);
            }
        }
        if (older == null) {
            throw new IllegalStateException("decision " + number + " in " + file + " was written before "
                    + Decision.SCHEMA + ", and nothing here reads those");
        }
        return older.apply(line);
    }

    /** The mapper decisions are written with, for a reader that turns a demo's own details back into its types. */
    public static ObjectMapper json() {
        return JSON;
    }
}
