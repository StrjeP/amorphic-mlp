package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;

/**
 * A catalogue a reader asks (spec 05): in-process ({@link FileCatalogue}) or its own service
 * ({@link RemoteCatalogue}). A reader doesn't care which: both answer the same lookups at the same version, and both
 * send change events to subscribers.
 */
public interface CatalogueSource extends Lookups {

    Address address();

    /** Where it runs, for people: "in-process, from catalogue.yaml" or "remote at http://catalogue:8080". */
    String describe();

    /**
     * Subscribes {@code subscriber}, or renews its lease, and says the current version. A lease not renewed in time
     * is dropped.
     */
    Renewal subscribe(Subscriber subscriber);

    /** Stops sending {@code subscriber} events. Best effort: the lease runs out anyway. */
    void unsubscribe(Subscriber subscriber);
}
