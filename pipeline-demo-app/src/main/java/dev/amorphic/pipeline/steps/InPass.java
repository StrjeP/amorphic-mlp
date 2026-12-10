package dev.amorphic.pipeline.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.composer.Fusible;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.Quality;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.util.List;
import java.util.stream.Stream;

/**
 * A team's step inside a pass (decision 11): the same work, a row at a time, with the {@link Work} it did. Only the
 * first part of a pass reads the orders, so only its work counts the pass; a part in the middle stages nothing; the
 * last part ends the pass as the step would on its own (staging its rows, or, for the sum, writing the report).
 */
abstract class InPass implements Fusible.Part {

    protected final DatasetStore store;
    protected final JsonNode request;
    private final Address schema;
    private final String team;
    protected long rowsIn;
    protected long rowsOut;
    protected long bytesRead;
    protected long bytesWritten;
    protected int passes;
    protected int copies;
    private String staged;
    private List<String> columns = List.of();
    private final List<Quality.Fact> facts = new java.util.ArrayList<>();

    InPass(DatasetStore store, JsonNode request, Address schema, String team) {
        this.store = store;
        this.request = request;
        this.schema = schema;
        this.team = team;
    }

    /** What the step does to the rows, one at a time. */
    abstract Stream<Row> each(Stream<Row> rows);

    /** The fields of its reply other than the orders and its work. */
    void fields(ObjectNode reply) {}

    /** Adds what it measured. */
    void fact(Quality.Fact fact) {
        facts.add(fact);
    }

    /** The rows as they are inside the pass, after this step: a dataset nothing stores, named for what it measured. */
    String inPass() {
        return "pass:" + team + "/" + TeamStep.text(request, "night") + "/orders";
    }

    @Override
    public Quality quality() {
        return new Quality(facts);
    }

    @Override
    public Stream<?> read() {
        DatasetStore.Read read = store.read(TeamStep.text(request, "orders"));
        passes = 1;
        bytesRead = read.bytes();
        List<String> cols = read.table().columns();
        return read.table().rows().stream().map(v -> new Row(cols, v));
    }

    @Override
    public Stream<?> through(Stream<?> rows) {
        return each(rows.map(Row.class::cast).peek(r -> rowsIn++)).peek(r -> {
            rowsOut++;
            columns = r.columns();
        });
    }

    @Override
    public void end(Stream<?> rows) {
        List<List<String>> out = through(rows).map(r -> ((Row) r).values()).toList();
        staged = TeamStep.staging(team, TeamStep.text(request, "night"));
        bytesWritten = store.write(staged, Table.of(columns, out));
        copies = 1;
    }

    @Override
    public Aspect reply() {
        ObjectNode reply = Envelope.body();
        if (staged != null) {
            reply.put("orders", staged);
        }
        fields(reply);
        reply.set(Work.FIELD, new Work(passes, copies, rowsIn, rowsOut, bytesRead, bytesWritten, staged).json());
        return new Aspect(schema, reply);
    }
}
