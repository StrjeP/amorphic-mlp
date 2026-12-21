package dev.amorphic.approval;

import java.util.List;

/**
 * Who must approve a proposal: anyone, one named person or role, or every one of a list of owners, each approving for
 * what is theirs. An approval says {@code by} (who gave it) and {@code as} (whom they answered for); for a named
 * approver or an owner, {@code as} is the name.
 */
public sealed interface Approvers {

    /** Any one person may approve it. */
    record Anyone() implements Approvers {}

    /** One person or role must: {@code finance}, {@code in-charge}. */
    record Named(String name) implements Approvers {}

    /** Every owner must, each for what is theirs. */
    record Every(List<Owner> owners) implements Approvers {

        public Every {
            if (owners == null || owners.isEmpty()) {
                throw new IllegalArgumentException("every one of no owners can't approve anything");
            }
            owners = List.copyOf(owners);
        }

        /** The owners' names, in order. */
        public List<String> names() {
            return owners.stream().map(Owner::name).toList();
        }
    }

    /** An owner, and what of theirs the proposal concerns. */
    record Owner(String name, List<String> concerns) {

        public Owner {
            concerns = concerns == null ? List.of() : List.copyOf(concerns);
        }
    }

    static Approvers anyone() {
        return new Anyone();
    }

    static Approvers named(String name) {
        return new Named(name);
    }

    static Approvers every(List<Owner> owners) {
        return new Every(owners);
    }
}
