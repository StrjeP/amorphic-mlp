package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Resolution;
import dev.amorphic.composer.Recipe;
import java.util.Optional;

/**
 * What a reader can ask the catalogue (spec 05, sections 10 and 11): a lookup by address in a context, and the two
 * broad reads, both for the system's own tooling. A catalogue answers them ({@link CatalogueSource}); so does a
 * reader's cache of answers ({@link CatalogueCache}).
 */
public interface Lookups {

    /** The catalogue's answer to {@code lookup}. */
    Answer lookup(Lookup lookup);

    /** Every capability and piece of tooling with all its versions: the catalogue without its outcomes and schemas. */
    CatalogueCopy listing();

    /** The rules the catalogue holds about itself. */
    Policy policy();

    /** The capability version at exactly {@code address}, read as tooling: where it may run, how it is reached. */
    default Optional<Catalogue.Version> entry(Address address) {
        return lookup(Lookup.tooling(address)).version(address);
    }

    /** As {@link #entry(Address)}, with only the {@code aspects} named (spec 05, section 18). */
    default Optional<Catalogue.Version> entry(Address address, String... aspects) {
        return lookup(Lookup.tooling(address, aspects)).version(address);
    }

    /** The recipe the catalogue chooses for {@code outcome} when {@code caller} asks to serve it. */
    default Resolution<Recipe> recipe(Address outcome, String caller) {
        return lookup(Lookup.of(outcome, caller, dev.amorphic.addressing.Visibility.Use.SERVE)).recipe();
    }

    /** The schema the catalogue chooses for {@code schema}. */
    default Resolution<Catalogue.Schema> schema(Address schema) {
        return lookup(Lookup.of(schema)).schema();
    }

    /** Lookups over a whole catalogue held in memory, at {@code changeNumber} (for tests and in-process use). */
    static Lookups over(Address catalogue, String changeNumber, Catalogue whole) {
        return new Lookups() {
            @Override
            public Answer lookup(Lookup lookup) {
                return Answer.of(catalogue, changeNumber, whole, null, lookup);
            }

            @Override
            public CatalogueCopy listing() {
                return new CatalogueCopy(catalogue, changeNumber, null, whole.acceptUndeclared(), Catalogue.listingOf(whole));
            }

            @Override
            public Policy policy() {
                return new Policy(catalogue, changeNumber, whole.acceptsUndeclared());
            }
        };
    }
}
