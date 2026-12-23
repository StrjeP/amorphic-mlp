package dev.amorphic.demo;

import dev.amorphic.demo.pricing.AddressTable;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.Notice;
import dev.amorphic.inventory.ObservedInventory;
import dev.amorphic.inventory.RemoteInventory;
import dev.amorphic.inventory.Tooling;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * The {@link Inventory} the app's call sites use. Each call goes where the live address table's
 * {@code inventory} entry says: {@code local} (or no entry) runs it in this app, {@code remote}
 * calls the inventory service at the url. Read on every call, so a new table applies at once.
 */
final class RoutedInventory implements Inventory, AutoCloseable {

    private final Supplier<AddressTable> table;
    private final ObservedInventory local;
    private final Map<String, RemoteInventory> remotes = new ConcurrentHashMap<>();

    RoutedInventory(Supplier<AddressTable> table, ObservedInventory local) {
        this.table = table;
        this.local = local;
    }

    @Override
    public Told tell(Notice notice, Duration timeout) {
        AddressTable.Binding b = table.get().tooling(Tooling.INVENTORY);
        return here(b) ? local.tell(notice, timeout)
                : remotes.computeIfAbsent(b.url(), RemoteInventory::new).tell(notice, timeout);
    }

    /** Whether the inventory in use is the one in this app. */
    boolean here() {
        return here(table.get().tooling(Tooling.INVENTORY));
    }

    private static boolean here(AddressTable.Binding b) {
        return b == null || "local".equals(b.type());
    }

    @Override
    public void close() {
        local.close();
    }

    @Override
    public Result observe(Duration timeout) {
        AddressTable.Binding b = table.get().tooling(Tooling.INVENTORY);
        if (here(b)) {
            return local.observe(timeout);
        }
        return remotes.computeIfAbsent(b.url(), RemoteInventory::new).observe(timeout);
    }
}
