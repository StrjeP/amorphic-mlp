package dev.amorphic.demo.pricing;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.inventory.Instances;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/** Public handle on the default binding factory. */
public final class BindingFactory {

    private BindingFactory() {}

    /**
     * Bindings that read the catalogue and the declared instances each time a table is resolved, so hand edits apply
     * with the next table, and that shake hands with every remote role before it is used.
     *
     * @param self the app's own instance: a local role is a part of it
     */
    /**
     * Bindings checked against the catalogue the table names (spec 05) and the declared instances, read each time a
     * table is resolved, that shake hands with every remote role before it is used.
     *
     * @param self the app's own instance: a local role is a part of it
     */
    public static ReloadableRouting.Binder binder(Supplier<Instances> instances, Instance self, MetaReader meta) {
        return (address, binding, catalogue) -> Bindings.bind(address, binding, catalogue, instances.get(), self, meta);
    }

    public static BiFunction<Address, AddressTable.Binding, Bound> reading(Supplier<Catalogue> catalogue,
            Supplier<Instances> instances, Instance self, MetaReader meta) {
        return (address, binding) -> Bindings.bind(address, binding, catalogue.get(), instances.get(), self, meta);
    }
}
