package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Candidate;
import java.util.Objects;
import java.util.Optional;

/**
 * One version of an action, as the catalogue lists it: its address, its contract, its standing and what it costs.
 * {@code withdrawn} holds a human's reason; {@code planned} means not built; {@code cost} is what one step of it
 * costs, as the catalogue says ({@link Cost#NONE} when it doesn't). {@code fusion}, or null, says how it can run inside
 * one pass with others ({@link Fusion}). {@code deprecated} means that what it was built for has a known problem, so nothing new
 * is planned with it.
 *
 * <p>{@code contract} is what a plan may rely on. That is more than the catalogue says when the version has been shown to meet
 * a newer specification than it was built for, and then {@code listed} is the contract in the catalogue. Otherwise the two are
 * the same.
 *
 * <p>An action is not a kind of its own: any catalogued version with a contract is one, so a capability such as
 * {@code pkg:amorphic/greeter@1.0?lang=java} is an action as soon as its contract is written down.
 */
public record Action(Address address, Contract contract, Optional<String> withdrawn, boolean planned, Cost cost,
        Fusion fusion, boolean deprecated, Contract listed) implements Candidate {

    public Action(Address address, Contract contract, Optional<String> withdrawn, boolean planned, Cost cost,
            Fusion fusion, boolean deprecated) {
        this(address, contract, withdrawn, planned, cost, fusion, deprecated, contract);
    }

    public Action(Address address, Contract contract, Optional<String> withdrawn, boolean planned, Cost cost,
            Fusion fusion) {
        this(address, contract, withdrawn, planned, cost, fusion, false);
    }

    public Action(Address address, Contract contract, Optional<String> withdrawn, boolean planned, Cost cost) {
        this(address, contract, withdrawn, planned, cost, null);
    }

    public Action(Address address, Contract contract, Optional<String> withdrawn, boolean planned) {
        this(address, contract, withdrawn, planned, Cost.NONE);
    }

    public Action {
        cost = cost == null ? Cost.NONE : cost;
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(contract, "contract");
        listed = listed == null ? contract : listed;
        if (!address.isPinned()) {
            throw new IllegalArgumentException(address + ": an action is one catalogued version, so it names its version");
        }
    }

    public static Action of(String address, Contract contract) {
        return new Action(Address.parse(address), contract, Optional.empty(), false);
    }

    /** This version, when it has been shown to keep {@code more} than the catalogue says it does. */
    public Action shownToKeep(Contract more) {
        return new Action(address, more, withdrawn, planned, cost, fusion, deprecated, listed);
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

    /** Whether it can run inside a pass with others: it says how, and it makes new data (a check passes data through). */
    public boolean isFusible() {
        return fusion != null && !contract.passesThrough();
    }

    public boolean canRun(Facts held) {
        return held.satisfyAll(contract.required());
    }

    @Override
    public String toString() {
        return address.toString();
    }
}
