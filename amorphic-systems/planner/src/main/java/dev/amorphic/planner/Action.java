package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Candidate;
import java.util.Objects;
import java.util.Optional;

/**
 * One version of an action, as the catalogue lists it: its address, its contract, and its standing.
 * {@code withdrawn} holds a human's reason; {@code planned} means not built.
 *
 * <p>An action is not a kind of its own: any catalogued version with a contract is one, so a capability such as
 * {@code pkg:amorphic/greeter@1.0?lang=java} is an action as soon as its contract is written down.
 */
public record Action(Address address, Contract contract, Optional<String> withdrawn, boolean planned)
        implements Candidate {

    public Action {
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(contract, "contract");
        if (!address.isPinned()) {
            throw new IllegalArgumentException(address + ": an action is one catalogued version, so it names its version");
        }
    }

    public static Action of(String address, Contract contract) {
        return new Action(Address.parse(address), contract, Optional.empty(), false);
    }

    public String name() {
        return address.name();
    }

    /** The action's major version: versions within it must keep each other's contracts. */
    public int major() {
        return address.version().orElseThrow().part(0);
    }

    @Override
    public boolean isWithdrawn() {
        return withdrawn.isPresent();
    }

    @Override
    public boolean isPlanned() {
        return planned;
    }

    public boolean canRun(Facts held) {
        return held.satisfyAll(contract.required());
    }

    @Override
    public String toString() {
        return address.toString();
    }
}
