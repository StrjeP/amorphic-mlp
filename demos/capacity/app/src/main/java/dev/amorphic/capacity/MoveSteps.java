package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.Quality;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The four steps of a move, for one item: copy, check, point, remove. Their order is worked out by the planner from
 * their contracts. Each can be run again, so a move stopped anywhere is finished by starting it again, and until the
 * last step the original is still there. The last one looks for itself before it removes anything.
 */
final class MoveSteps extends Parts {

    private static final Address COPIED = Address.parse("pkg:schema/copied@1.0");
    private static final Address MOVED = Address.parse("pkg:schema/moved@1.0");

    private final Store store;
    private final Supplier<LocalDate> night;
    private Consumer<String> before = step -> {};

    MoveSteps(Instance self, Store store, Supplier<LocalDate> night) {
        this.store = store;
        this.night = night;
        add(self, "copy-item", COPIED, (q, r, f) -> step("copy-item", q, r, this::copy));
        add(self, "check-copy", COPIED, (q, r, f) -> step("check-copy", q, r, this::check));
        add(self, "point-name", COPIED, (q, r, f) -> step("point-name", q, r, this::point));
        add(self, "remove-original", MOVED, (q, r, f) -> step("remove-original", q, r, this::remove));
    }

    /** Tells {@code listener} each time a step is about to run, so a test can stop a move there. */
    void before(Consumer<String> listener) {
        this.before = listener;
    }

    private interface Step {
        void run(JsonNode request, ObjectNode reply);
    }

    private void step(String name, JsonNode request, ObjectNode reply, Step step) {
        before.accept(name);
        step.run(request, reply);
    }

    /** One copy being worked on: which item, from where, to where, and the original's hash. */
    private record Copy(Address item, Address from, Address to, String hash, JsonNode body) {
        static Copy of(JsonNode request) {
            JsonNode c = request.path("copy");
            return new Copy(Address.parse(text(c, "item")), Address.parse(text(c, "from")), Address.parse(text(c, "to")),
                    text(c, "hash"), c);
        }
    }

    private void copy(JsonNode request, ObjectNode reply) {
        Address item = Address.parse(text(request, "item"));
        Address to = Address.parse(text(request, "to"));
        text(request.path("approval"), "by"); // nothing is copied that nobody approved
        Address from = to.equals(Store.DISK) ? Store.SLOWER : Store.DISK;
        Disk there = store.at(to);
        Disk.Item original = found(store.at(from), item, "there is no " + item + " on " + from.name() + " to move");
        String hash = store.at(from).hash(original);
        Disk.Item held = in(there, item);
        if (held == null || !there.hash(held).equals(hash)) { // a good copy left by a move that stopped is used as it is
            if (held != null) {
                there.delete(held);
            }
            store.at(from).files(original).forEach(f -> there.write(f, store.at(from).read(f)));
        }
        ObjectNode copy = Envelope.body().put("item", item.toString()).put("from", from.toString())
                .put("to", to.toString()).put("hash", hash);
        copy.set("approval", request.path("approval"));
        reply.set("copy", copy);
    }

    private void check(JsonNode request, ObjectNode reply) {
        Copy c = Copy.of(request);
        same(c);
        reply.set("copy", c.body());
    }

    private void point(JsonNode request, ObjectNode reply) {
        Copy c = Copy.of(request);
        JsonNode approval = c.body().path("approval");
        store.point(new Store.Place(c.item().toString(), c.to().toString(), c.hash(), night.get(),
                text(approval, "proposal"), text(approval, "by")));
        reply.set("copy", c.body());
    }

    private void remove(JsonNode request, ObjectNode reply) {
        Copy c = Copy.of(request);
        if (!store.place(c.item().toString()).equals(c.to())) {
            throw new IllegalStateException(c.item() + " is still found on " + c.from().name() + ", so it stays there");
        }
        same(c);
        Disk from = store.at(c.from());
        from.delete(found(from, c.item(), "there is no original of " + c.item() + " to remove"));
        reply.set("moved", Envelope.body().put("item", c.item().toString()).put("to", c.to().toString()));
    }

    /** The copy has the original's hash, or the move goes no further. */
    private void same(Copy c) {
        Disk there = store.at(c.to());
        Disk.Item copy = found(there, c.item(), "there is no copy of " + c.item() + " on " + c.to().name());
        if (!there.hash(copy).equals(c.hash())) {
            throw new IllegalStateException("the copy of " + c.item() + " isn't the same as the original");
        }
    }

    private static Disk.Item in(Disk disk, Address item) {
        return disk.item(item.name(), item.qualifiers().get("id")).orElse(null);
    }

    private static Disk.Item found(Disk disk, Address item, String orElse) {
        Disk.Item held = in(disk, item);
        if (held == null) {
            throw new IllegalStateException(orElse);
        }
        return held;
    }
}
