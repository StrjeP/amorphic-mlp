package dev.amorphic.inventory;

import dev.amorphic.addressing.Address;
import java.util.Objects;

/**
 * What whoever deploys things tells the inventory beforehand (spec 07, section 5), so that what happens next isn't taken
 * for a fault. It is no evidence that anything worked: only a look shows that.
 *
 * @param planned whether the version is about to be started, or stopped on purpose
 * @param where   the address it is reached at
 * @param by      who is doing it, or null
 * @param why     in words, for one being stopped; null if nothing is said
 */
public record Notice(Planned planned, Address version, String where, String by, String why) {

    public enum Planned { STARTING, STOPPING }

    public Notice {
        Objects.requireNonNull(planned, "a notice says whether the version is starting or stopping");
        if (version == null || !version.isPinned()) {
            throw new IllegalArgumentException("a notice is about exactly one version; got " + version);
        }
        if (where == null || !where.contains("://")) {
            throw new IllegalArgumentException("a notice says where the version is reached, a URL; got " + where);
        }
    }
}
