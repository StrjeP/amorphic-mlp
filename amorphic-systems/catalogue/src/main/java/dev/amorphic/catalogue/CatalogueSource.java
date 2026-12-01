package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;

/**
 * Where a reader gets the catalogue (spec 05): in-process ({@link FileCatalogue}) or from its own service
 * ({@link RemoteCatalogue}). A reader doesn't care which: both serve the same content at the same version, and both
 * send change events to subscribers.
 */
public interface CatalogueSource {

    Address address();

    /** Where it runs, for people: "in-process, from catalogue.yaml" or "remote at http://catalogue:8080". */
    String describe();

    /** The whole catalogue as of now. */
    CatalogueCopy read();

    /**
     * Subscribes {@code subscriber}, or renews its lease, and says the current version. A lease not renewed in time
     * is dropped.
     */
    Renewal subscribe(Subscriber subscriber);

    /** Stops sending {@code subscriber} events. Best effort: the lease runs out anyway. */
    void unsubscribe(Subscriber subscriber);
}
