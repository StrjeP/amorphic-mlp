package dev.amorphic.inventory;

import dev.amorphic.addressing.Address;
import java.util.Map;

/**
 * The tooling's catalogue addresses and its address-table entries. The catalogue, inventory and governor
 * are routed by the address table like any capability; with no entry they run in-process in the demo app.
 */
public final class Tooling {

    /** Address-table and catalogue names. */
    public static final String INVENTORY = "inventory";
    public static final String GOVERNOR = "governor";
    public static final String CATALOGUE = "catalogue";

    public static final Address INVENTORY_ADDRESS = Address.parse("pkg:amorphic/inventory@0.1?lang=java");
    public static final Address GOVERNOR_ADDRESS = Address.parse("pkg:amorphic/governor@0.1?lang=java");
    public static final Address CATALOGUE_ADDRESS = Address.parse("pkg:amorphic/catalogue@0.1?lang=java");

    private Tooling() {}

    /** Where the tooling runs when the address table doesn't route it. Shown against its catalogue entry. */
    public static Map<Address, String> defaultPlacements() {
        String inApp = "in-process in the demo app (no address-table entry, so the default)";
        return Map.of(INVENTORY_ADDRESS, inApp, GOVERNOR_ADDRESS, inApp, CATALOGUE_ADDRESS, inApp);
    }
}
