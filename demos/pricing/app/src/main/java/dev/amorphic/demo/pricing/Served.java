package dev.amorphic.demo.pricing;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.concierge.History;
import dev.amorphic.governor.Decision;
import dev.amorphic.governor.DecisionLog;
import dev.amorphic.inventory.Http;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Which versions have served, and where: read from the address table in use, and from every one that the record of
 * decisions says was put into use before it. A table that was approved and never applied has served nobody.
 */
public final class Served implements History {

    private final Supplier<AddressTable> live;
    private final DecisionLog decisions;

    public Served(Supplier<AddressTable> live, DecisionLog decisions) {
        this.live = live;
        this.decisions = decisions;
    }

    @Override
    public boolean served(Address version, String where) {
        return serves(live.get(), version, where) || decisions.read().stream()
                .filter(d -> d.table() != null && d.generation() != null)
                .anyMatch(d -> serves(table(d), version, where));
    }

    private static AddressTable table(Decision d) {
        try {
            return AddressTable.parse(d.table(), "of " + d.at());
        } catch (AddressTableException e) {
            // A table this app can't read any more. It says nothing either way.
            return null;
        }
    }

    private static boolean serves(AddressTable table, Address version, String where) {
        AddressTable.Capability c = table == null ? null : table.capabilities().get(version.name());
        if (c == null || c.serve() == null || c.serve().address() == null || c.serve().binding() == null) {
            return false;
        }
        AddressTable.Binding b = c.serve().binding();
        try {
            return Address.parse(c.serve().address()).equals(version)
                    && Objects.equals("local".equals(b.type()) ? null : trimmed(b.url()), trimmed(where));
        } catch (AddressException e) {
            return false;
        }
    }

    private static String trimmed(String url) {
        return url == null ? null : Http.base(url);
    }
}
